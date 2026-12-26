# 期末复习 · 大一上六科（安卓 App）

把六份期末复习资料装进一个离线安卓 App：3 个互动网页（C 语言 / 习思 / 英语）+ 3 份 PDF 讲义（高数 / 物理 / 计算思维导论）。

![首页](docs/preview_hub.png)

## 下载安装

- APK：本仓库 [Releases](../../releases/latest) 里的 `FinalReview-v1.1.apk`（约 12.3 MB），或本地 `build/FinalReview-v1.1.apk`
- 系统要求：Android 7.0（API 24）及以上，安装时允许「未知来源」
- **应用内更新**：v1.1 起，首页底部有「检查更新 · 当前 vX.Y」按钮，启动时也会静默检查一次。发现新版本 → 弹窗说明更新内容 → 下载（进度条）→ 调起系统安装确认（首次需允许本应用「安装未知应用」）。更新源是本仓库的 GitHub Releases：`releases/latest/download/latest.json`（版本清单）+ 同名 APK，均由 push tag 触发的 Actions 自动发布（`.github/workflows/release.yml`）

## 功能

**首页与资料**
- 六科卡片、今日日期、「继续上次」、习思 / 英语掌握进度（读取各自 localStorage 存档）
- C 语言单页内置；3 份 PDF 逐页 2x WebP：双指缩放、页码跟随滚动、底部目录抽屉（高数 50 条书签 / 物理 7 章 / 计算思维 6 章）、回到顶部
- 状态栏颜色随页面切换；自适应图标「过」

**习思 · 按题型的新学习方式**
- **填空题 → 四选一自动判分**：题干 + 4 个答案选项（干扰项按相似度从同类型答案里挑选、稳定打乱），点选立即判对错并给出正确答案；答对升「学习中」，答错自动回到本组后段重练
- **简答题 → 逐点核对**：答案拆成 ① ② ③ 要点，先遮住只给条数；在脑中背出后逐条点开核对（可「全部展开 / 收起」），再自评「背全了 / 没背全」；随机测试里要点全展开后自评

**英语 · 四个板块各有各的练法（全部自动判分，不再自评）**
- **选择题 → 并入学习流程**：学新题 / 复习巩固 / 随机测试与翻译、填空一致；卡面点选 A–D 立即判分，弹出答案 + 译文 + 选项翻译；答错自动回队重练
- **翻译 → 词块拼句**：中文题干 + 打乱的英文词块，按语序点词成句（可退回、可「提示首词」「看答案」），提交后整句比对
- **填空 → 选词 + 词形变化（两步）**：第 1 步从词库里选词（5 个候选，含同单元干扰词；短语题直接填入），第 2 步把选中的词变成句子需要的正确形式（4 个词形选项，如 create → creativity），两步全对才算过；可「重新选词」「看中文提示」「看答案」，支持双空题（complicated / foreseen）
- **作文 → 范文选词填空**：每篇自动挖掉 5–6 个关键词，词库掺 3 个干扰词；点空格 → 点词块（点错计试错），全对通关并在标签打 ✓，可「重做」

**通用学习体验**
- **断点续学**：学习会话、随机测试实时存盘；退出或关 App 再进来自动回到上次那张卡；首页 / 板块页有「继续 …」横条（可继续或 ✕ 放弃）
- **撤回上一题**：播放器右上 ↩、小结页「撤回上一题」、Ctrl+Z
- **学习记录卡**：今日已学、连续天数、累计题次、近 7 天柱状图、最近 3 次学习 / 测试结果
- **存档双保险**：学习数据除 WebView localStorage 外，同步镜像到原生 SharedPreferences，进页面自动回灌
- 键盘快捷键：选择题 A–D / 1–4、Enter 下一题；触控 `touch-action: manipulation`、轻提示 toast

| 习思 · 四选一 | 习思 · 逐点核对 | 习思 · 首页续学与记录 |
| --- | --- | --- |
| ![习思四选一](docs/preview_xis_option.png) | ![习思逐点核对](docs/preview_xis_points.png) | ![习思首页](docs/preview_xis_home.png) |

| 英语 · 选择题自动判分 | 英语 · 词块拼句 | 英语 · 作文选词填空 |
| --- | --- | --- |
| ![选择题](docs/preview_eng_choice.png) | ![翻译](docs/preview_eng_translate.png) | ![作文](docs/preview_eng_essay.png) |

| 英语填空 · 第 1 步 选词 | 英语填空 · 第 2 步 变形 |
| --- | --- |
| ![选词](docs/preview_eng_fill.png) | ![变形](docs/preview_eng_fill_form.png) |

## 结构

```
app/                          原生壳工程
  src/.../MainActivity.java   WebView 本地源（appassets.local）+ 桥接（状态栏配色 / 存档镜像 / __store.js / 检查更新-下载-安装）
  src/.../InstallResultReceiver.java  系统安装结果回调（拉起安装确认界面）
  assets/www/                 构建产物：index.html（首页）、c/xis/eng.html、pdf/*.html + 页图
  res/                        图标、主题
update/                       当前待发布的更新包：FinalReview-vX.Y.apk + latest.json（App 内更新清单）+ notes.md
.github/workflows/release.yml  push tag v* 时自动创建 GitHub Release 并上传 update/ 里的文件
web/
  hub.html                    首页源文件
  xis.html / eng.html         习思、英语（增强版源文件：四选一 / 逐点核对 / 词块拼句 / 选词+变形 / 选词填空 / 续学 / 撤回 / 记录）
  c.html                      C 语言（原样复制）
  pdf_template.html           PDF 阅读页模板
  icon_full.svg / icon_fg.svg 图标矢量源
scripts/
  build_content.py            复制 HTML、PDF→WebP、提取目录、生成阅读页与首页
  make_icon.py                无头 Edge 渲染 SVG → 各密度 mipmap
  attach_assets.py            向 base.apk 追加 classes.dex 与 assets/（正斜杠路径）
  build_apk.sh                构建、签名全流程
docs/                         预览截图
```

## 重新构建

| 组件 | 版本 | 用途 |
| --- | --- | --- |
| JDK | 21 | javac / keytool |
| Android build-tools | 34 | aapt2 / zipalign / apksigner |
| Android build-tools | 36 | d8 |
| Android platform | android-34 | android.jar |
| Python 3 + pymupdf + Pillow | 3.14 | build_content.py / attach_assets.py |
| Edge（Chromium） | — | make_icon.py 渲染 SVG 图标 |

```bash
python scripts/make_icon.py   # 仅图标变更时需要
bash scripts/build_apk.sh     # 组装内容 + 构建 + 签名（版本号读 app/AndroidManifest.xml）
```

工具链默认复用 `../2026-12-06/cd0e73be/build`（`TOOLS` 环境变量可覆盖）；三份 PDF 默认从 `最终复习题` 目录读取（`REVIEW_SRC` 可覆盖）。
签名密钥 `build/keystore.jks` 不进仓库；升级安装必须沿用同一密钥，请自行备份。

## 发布新版本

1. 改 `app/AndroidManifest.xml`：`versionCode` +1、`versionName` 改成新版本号
2. 运行 `bash scripts/release.sh "更新说明1|更新说明2"`：自动构建 → 更新 `update/`（APK + latest.json + notes.md）→ 提交 → 打 tag `vX.Y` → 推送
3. 等约 1 分钟，tag 触发的 GitHub Actions 会创建 Release 并挂上 APK 与 `latest.json`
4. 用户手机上的 App 启动或点「检查更新」即可看到新版本并应用内更新

## 说明

- 资料内容为 2026-12-25 的版本快照，原文件更新后需重新构建。
- 仅供个人学习使用。
