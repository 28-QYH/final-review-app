# -*- coding: utf-8 -*-
"""把六份复习资料组装进 app/assets/www：
- 三个 HTML 单页应用原样复制（改成 ASCII 文件名）
- 三个 PDF 逐页渲染为 WebP（2x，约 150dpi），并从书签/正文提取目录，生成阅读页
- hub 页 web/hub.html 复制为 index.html
"""
import io
import json
import os
import re
import shutil
import sys

import pymupdf
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.environ.get('REVIEW_SRC', r'C:\Users\Xu\Desktop\学习资料\大一上期末考题\最终复习题')
WWW = os.path.join(ROOT, 'app', 'assets', 'www')
WEB = os.path.join(ROOT, 'web')

# 三个 HTML 源文件放在工程 web/ 下（xis/eng 为增强版）
HTML_MAP = [
    ('c.html', 'c.html'),
    ('xis.html', 'xis.html'),
    ('eng.html', 'eng.html'),
]

PDF_MAP = [
    {
        'file': '高等数学.pdf', 'tag': 'gaoshu', 'title': '高等数学（上册）', 'accent': '#2f5c9e', 'toc': 'bookmarks',
    },
    {
        'file': '物理.pdf', 'tag': 'wuli', 'title': '物理', 'accent': '#0f6b7d', 'toc': 'sections',
        'toc_start': 0, 'toc_maxlen': 24,
    },
    {
        'file': '计算思维导论.pdf', 'tag': 'jisuan', 'title': '计算思维导论', 'accent': '#5d4a86', 'toc': 'sections',
        'toc_start': 2, 'toc_maxlen': 12,
    },
]

PAGE_W, PAGE_H = 1191, 1684  # 595.3x841.9pt @2x


def extract_toc(doc, spec):
    if spec['toc'] == 'bookmarks':
        toc = doc.get_toc(simple=True)
        assert len(toc) >= 10, '高数 PDF 书签为空'
        return [[lv, title, pg] for lv, title, pg in toc]
    # 正文里找 “一、xxx” 这类章节标题
    out = []
    seen = set()
    maxlen = spec.get('toc_maxlen', 24)
    for i in range(spec.get('toc_start', 0), len(doc)):
        for ln in doc[i].get_text().splitlines():
            s = ln.strip()
            if len(s) > maxlen or '：' in s or ':' in s:
                continue
            if re.match(r'^[一二三四五六七八九十]+、', s) and s not in seen:
                seen.add(s)
                out.append([1, s, i + 1])
    return out


def build_pdf(spec, template):
    src = os.path.join(SRC, spec['file'])
    tag = spec['tag']
    outdir = os.path.join(WWW, 'pdf', tag)
    os.makedirs(outdir, exist_ok=True)
    doc = pymupdf.open(src)
    n = len(doc)
    total = 0
    for i in range(n):
        pix = doc[i].get_pixmap(matrix=pymupdf.Matrix(2, 2), alpha=False)
        im = Image.frombytes('RGB', (pix.width, pix.height), pix.samples)
        buf = io.BytesIO()
        im.save(buf, 'WEBP', quality=82, method=4)
        data = buf.getvalue()
        total += len(data)
        with open(os.path.join(outdir, 'p%02d.webp' % (i + 1)), 'wb') as f:
            f.write(data)
    toc = extract_toc(doc, spec)
    doc.close()

    imgs = []
    for i in range(1, n + 1):
        eager = '' if i <= 2 else ' loading="lazy" decoding="async"'
        imgs.append(
            '  <section class="pg" id="p%d"><img src="%s/p%02d.webp" width="%d" height="%d" '
            'alt="第 %d 页"%s></section>' % (i, tag, i, PAGE_W, PAGE_H, i, eager)
        )
    html = (template
            .replace('{{TITLE}}', spec['title'])
            .replace('{{ACCENT}}', spec['accent'])
            .replace('{{N}}', str(n))
            .replace('{{IMGS}}', '\n'.join(imgs))
            .replace('{{TOC}}', json.dumps(toc, ensure_ascii=False)))
    with open(os.path.join(WWW, 'pdf', tag + '.html'), 'w', encoding='utf-8') as f:
        f.write(html)
    print('[pdf] %-8s %2d pages  %5.1f MB  toc=%d' % (tag, n, total / 1048576, len(toc)))
    return n


def main():
    if os.path.isdir(WWW):
        shutil.rmtree(WWW)
    os.makedirs(os.path.join(WWW, 'pdf'), exist_ok=True)

    for src_name, dst_name in HTML_MAP:
        shutil.copyfile(os.path.join(WEB, src_name), os.path.join(WWW, dst_name))
        print('[html] %s -> %s' % (src_name, dst_name))

    shutil.copyfile(os.path.join(WEB, 'hub.html'), os.path.join(WWW, 'index.html'))

    with open(os.path.join(WEB, 'pdf_template.html'), encoding='utf-8') as f:
        template = f.read()
    for spec in PDF_MAP:
        build_pdf(spec, template)

    size = 0
    count = 0
    for dp, _, fns in os.walk(WWW):
        for fn in fns:
            size += os.path.getsize(os.path.join(dp, fn))
            count += 1
    print('www total: %d files, %.1f MB' % (count, size / 1048576))


if __name__ == '__main__':
    sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8')
    main()
