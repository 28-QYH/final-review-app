#!/usr/bin/env bash
# 构建「期末复习」APK：组装内容 -> aapt2 资源/资产 -> javac -> d8 -> 附加 dex -> zipalign -> 签名
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
# 工具链复用之前 gaoshu-trainer 工程里下好的那一套；可用 TOOLS 环境变量覆盖
TOOLS="${TOOLS:-/c/Users/Xu/Documents/Qoder/2026-12-06/cd0e73be/build}"
BT="$TOOLS/android-14"
D8BT="$TOOLS/android-16"
PLATFORM="$TOOLS/android-34-ext12/android.jar"
JDK="$TOOLS/jdk-21.0.13.1+2"
OUT="$ROOT/build/out"
# 版本号只在 AndroidManifest.xml 里改一处
VC=$(grep -o 'android:versionCode="[0-9]*"' "$ROOT/app/AndroidManifest.xml" | grep -o '[0-9]*')
VN=$(grep -o 'android:versionName="[^"]*"' "$ROOT/app/AndroidManifest.xml" | sed 's/.*="//; s/"$//')
if [ -z "$VC" ] || [ -z "$VN" ]; then echo "无法从 AndroidManifest.xml 读取版本号" >&2; exit 1; fi
FINAL="$ROOT/build/FinalReview-v$VN.apk"
echo "version: $VN (code $VC)"

export JAVA_HOME="$JDK"
export PATH="$JDK/bin:$PATH"

for p in "$BT/aapt2.exe" "$BT/zipalign.exe" "$BT/lib/apksigner.jar" "$D8BT/lib/d8.jar" "$PLATFORM" "$JDK/bin/javac"; do
  if [ ! -e "$p" ]; then echo "缺少工具链组件: $p" >&2; exit 1; fi
done

echo "[1/7] 组装网页内容 (build_content.py)"
python "$ROOT/scripts/build_content.py"

rm -rf "$OUT"
mkdir -p "$OUT/classes" "$OUT/dex"

echo "[2/7] aapt2 compile"
"$BT/aapt2.exe" compile --dir "$ROOT/app/res" -o "$OUT/res.zip"

echo "[3/7] aapt2 link"
"$BT/aapt2.exe" link \
  -o "$OUT/base.apk" \
  -I "$PLATFORM" \
  --manifest "$ROOT/app/AndroidManifest.xml" \
  --min-sdk-version 24 \
  --target-sdk-version 34 \
  --version-code "$VC" \
  --version-name "$VN" \
  "$OUT/res.zip"

echo "[4/7] javac"
find "$ROOT/app/src" -name '*.java' | while read -r f; do cygpath -w "$f"; done > "$OUT/sources.txt"
"$JDK/bin/javac" --release 8 -encoding UTF-8 -classpath "$PLATFORM" \
  -d "$OUT/classes" @"$OUT/sources.txt"

echo "[5/7] d8 -> classes.dex"
find "$OUT/classes" -name '*.class' | while read -r f; do cygpath -w "$f"; done > "$OUT/classes.txt"
"$JDK/bin/java" -cp "$D8BT/lib/d8.jar" com.android.tools.r8.D8 \
  --lib "$PLATFORM" --min-api 24 --release \
  --output "$OUT/dex" @"$OUT/classes.txt"

echo "[6/7] attach dex + assets, then zipalign"
python "$ROOT/scripts/attach_assets.py" "$OUT/base.apk" "$OUT/dex/classes.dex" "$ROOT/app/assets"
"$BT/zipalign.exe" -f -p 4 "$OUT/base.apk" "$OUT/aligned.apk"

echo "[7/7] sign"
if [ ! -f "$ROOT/build/keystore.jks" ]; then
  "$JDK/bin/keytool" -genkeypair -noprompt \
    -keystore "$ROOT/build/keystore.jks" -alias finalreview \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass finalreview2026 -keypass finalreview2026 \
    -dname "CN=Final Review, O=Study, C=CN"
fi

"$JDK/bin/java" -cp "$BT/lib/apksigner.jar" com.android.apksigner.ApkSignerTool sign \
  --ks "$ROOT/build/keystore.jks" --ks-key-alias finalreview \
  --ks-pass pass:finalreview2026 --key-pass pass:finalreview2026 \
  --out "$FINAL" "$OUT/aligned.apk"

"$JDK/bin/java" -cp "$BT/lib/apksigner.jar" com.android.apksigner.ApkSignerTool verify --print-certs "$FINAL"

echo "==== built: $FINAL"
ls -lh "$FINAL"
