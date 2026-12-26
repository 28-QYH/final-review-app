#!/usr/bin/env bash
# 发布新版本：先改 app/AndroidManifest.xml 里的 versionCode / versionName，再运行
#   bash scripts/release.sh ["更新说明，用 | 分隔多条"] [--no-push]
# 流程：构建 APK -> 更新 update/（APK + latest.json + notes.md）-> 提交 -> 打 tag -> 推送触发 GitHub Release
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

NOTE_ARG="${1:-}"
PUSH=1
if [ "$NOTE_ARG" = "--no-push" ]; then NOTE_ARG=""; PUSH=0; fi
[ "${2:-}" = "--no-push" ] && PUSH=0

VC=$(grep -o 'android:versionCode="[0-9]*"' app/AndroidManifest.xml | grep -o '[0-9]*')
VN=$(grep -o 'android:versionName="[^"]*"' app/AndroidManifest.xml | sed 's/.*="//; s/"$//')
[ -n "$VC" ] && [ -n "$VN" ] || { echo "读不到版本号" >&2; exit 1; }
echo "release: v$VN (code $VC)"

bash scripts/build_apk.sh
mkdir -p update
rm -f update/*.apk
cp "build/FinalReview-v$VN.apk" "update/FinalReview-v$VN.apk"
SIZE=$(stat -c %s "update/FinalReview-v$VN.apk")

python - "$VC" "$VN" "$SIZE" "$NOTE_ARG" <<'PY'
import json, sys, io
vc, vn, size, notes = sys.argv[1], sys.argv[2], int(sys.argv[3]), sys.argv[4]
lines = [x.strip() for x in notes.replace('\\n', '\n').split('|') if x.strip()] or ['优化与修复']
with io.open('update/latest.json', 'w', encoding='utf-8') as f:
    json.dump({
        'versionCode': int(vc),
        'versionName': vn,
        'apk': 'FinalReview-v%s.apk' % vn,
        'size': size,
        'notes': '\n'.join('· ' + x for x in lines),
    }, f, ensure_ascii=False, indent=2)
    f.write('\n')
with io.open('update/notes.md', 'w', encoding='utf-8') as f:
    f.write('## 更新内容\n\n' + '\n'.join('- ' + x for x in lines) + '\n')
print('update/latest.json + notes.md written')
PY

git add update app web scripts README.md .github .gitignore
if git diff --cached --quiet; then echo "没有需要提交的改动"; else
  git commit -m "release: v$VN"
fi
git tag -f "v$VN"
if [ "$PUSH" = "1" ]; then
  git push origin main
  git push origin "v$VN"
  echo "已推送 tag v$VN，稍等 1 分钟左右 GitHub Actions 会自动创建 Release"
else
  echo "已本地提交并打 tag（--no-push）"
fi
