# -*- coding: utf-8 -*-
"""生成启动图标：用无头 Edge 把 web/icon_*.svg 渲染成 1024 PNG，
再用 Pillow 输出各密度 mipmap（ic_launcher.png 圆角方形 + ic_launcher_fg.png 自适应前景）。"""
import os
import subprocess
import sys
import time

from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
WEB = os.path.join(ROOT, 'web')
BUILD = os.path.join(ROOT, 'build')
RES = os.path.join(ROOT, 'app', 'res')
EDGE = os.environ.get('EDGE', r'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe')

LEGACY = {'mdpi': 48, 'hdpi': 72, 'xhdpi': 96, 'xxhdpi': 144, 'xxxhdpi': 192}
FG = {'mdpi': 108, 'hdpi': 162, 'xhdpi': 216, 'xxhdpi': 324, 'xxxhdpi': 432}


def render_svg(svg_path, png_path, transparent=False):
    ud = os.path.join(BUILD, 'edge_profile_icon')
    args = [
        EDGE, '--headless=new', '--disable-gpu', '--hide-scrollbars', '--no-first-run',
        '--force-device-scale-factor=1', '--window-size=1024,1024',
        '--user-data-dir=' + ud, '--virtual-time-budget=2500',
        '--screenshot=' + png_path,
    ]
    if transparent:
        args.append('--default-background-color=00000000')
    args.append('file:///' + svg_path.replace('\\', '/'))
    subprocess.run(args, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=90)
    for _ in range(20):
        if os.path.exists(png_path):
            break
        time.sleep(0.5)
    assert os.path.exists(png_path), 'Edge render failed: ' + png_path
    time.sleep(0.8)


def rounded_mask(size, radius):
    mask = Image.new('L', (size, size), 0)
    d = ImageDraw.Draw(mask)
    d.rounded_rectangle((0, 0, size - 1, size - 1), radius=radius, fill=255)
    return mask


def main():
    os.makedirs(BUILD, exist_ok=True)
    full_png = os.path.join(BUILD, 'icon_full_1024.png')
    fg_png = os.path.join(BUILD, 'icon_fg_1024.png')
    for p in (full_png, fg_png):
        if os.path.exists(p):
            os.remove(p)
    render_svg(os.path.join(WEB, 'icon_full.svg'), full_png, transparent=False)
    render_svg(os.path.join(WEB, 'icon_fg.svg'), fg_png, transparent=True)

    full = Image.open(full_png).convert('RGB')
    # 圆角方形旧式图标
    legacy = full.convert('RGBA')
    legacy.putalpha(rounded_mask(1024, int(1024 * 0.235)))
    legacy.save(os.path.join(BUILD, 'icon_preview.png'))

    fg = Image.open(fg_png).convert('RGBA')

    for key, px in LEGACY.items():
        d = os.path.join(RES, 'mipmap-' + key)
        os.makedirs(d, exist_ok=True)
        legacy.resize((px, px), Image.LANCZOS).save(os.path.join(d, 'ic_launcher.png'))
    for key, px in FG.items():
        d = os.path.join(RES, 'mipmap-' + key)
        fg.resize((px, px), Image.LANCZOS).save(os.path.join(d, 'ic_launcher_fg.png'))

    # 小尺寸预览（120px，看辨不辨得住）
    prev = legacy.resize((120, 120), Image.LANCZOS)
    bg = Image.new('RGBA', (140, 140), (236, 232, 222, 255))
    bg.alpha_composite(prev, (10, 10))
    bg.convert('RGB').save(os.path.join(BUILD, 'icon_small_preview.png'))
    print('icons done')


if __name__ == '__main__':
    sys.stdout.reconfigure(encoding='utf-8')
    main()
