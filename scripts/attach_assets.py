# -*- coding: utf-8 -*-
"""向 aapt2 link 产出的 base.apk 追加 classes.dex 与 assets/ 目录。
Windows 版 aapt2 的 -A 会写出反斜杠路径（assets\\www\\...），Android 按 / 找不到，
所以 assets 不走 -A，这里用正斜杠条目名逐个写入。"""
import os
import sys
import zipfile


def main():
    apk, dex, assets_dir = sys.argv[1], sys.argv[2], sys.argv[3]
    with zipfile.ZipFile(apk, 'a', zipfile.ZIP_DEFLATED) as z:
        existing = set(z.namelist())
        if 'classes.dex' not in existing:
            z.write(dex, 'classes.dex')
        n = 0
        for dp, _, fns in os.walk(assets_dir):
            for fn in sorted(fns):
                full = os.path.join(dp, fn)
                rel = os.path.relpath(full, assets_dir).replace('\\', '/')
                name = 'assets/' + rel
                if name in existing:
                    continue
                z.write(full, name, compress_type=zipfile.ZIP_DEFLATED)
                n += 1
    print('attached dex + %d assets' % n)


if __name__ == '__main__':
    main()
