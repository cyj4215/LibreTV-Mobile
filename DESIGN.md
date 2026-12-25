---
name: LibreTV Mobile
description: 纸上影单：纸白底、墨黑字、细线与衬线标题的 Android 原生影音客户端；播放器区域为全黑影院。
colors:
  paper: "#F4F1E8"
  ink: "#111111"
  paper-surface: "#FBFAF6"
  paper-muted: "#686868"
  paper-line: "#C8C4BA"
  paper-variant: "#E7E3D9"
  paper-outline-variant: "#DDD9CF"
  paper-container-low: "#F8F5EE"
  paper-container: "#F2EFE6"
  paper-container-high: "#ECE8DE"
  paper-container-highest: "#E5E1D6"
  paper-dim: "#E9E5DB"
  paper-tertiary: "#5F5C54"
  paper-tertiary-container: "#E3DFD5"
  paper-error-container: "#F6DEDB"
  ink-background: "#0B0B0B"
  ink-text: "#F3F1EA"
  ink-surface: "#141414"
  ink-muted: "#A6A39B"
  ink-line: "#2D2D2A"
  ink-variant: "#20201D"
  ink-outline-variant: "#3A3935"
  ink-container-low: "#111110"
  ink-container: "#171715"
  ink-container-high: "#1F1E1B"
  ink-container-highest: "#272622"
  ink-container-lowest: "#080808"
  ink-surface-bright: "#32312D"
  ink-tertiary: "#CFCABC"
  ink-tertiary-container: "#3B3833"
  ink-error-container: "#93000A"
  error-light: "#B3261E"
  error-dark: "#FFB4AB"
  player-black: "#000000"
  player-scrim: "rgba(0, 0, 0, 0.65)"
  player-panel: "rgba(0, 0, 0, 0.67)"
  player-muted: "rgba(255, 255, 255, 0.8)"
  player-track: "rgba(255, 255, 255, 0.13)"
  player-buffered: "rgba(255, 255, 255, 0.4)"
  rating-scrim: "rgba(0, 0, 0, 0.65)"
  banner-scrim: "rgba(0, 0, 0, 0.65)"
typography:
  display:
    fontFamily: "serif"
  headline:
    fontFamily: "serif"
  title-large:
    fontFamily: "serif"
  title-medium:
    fontFamily: "serif"
  title-small:
    fontFamily: "serif"
  body:
    fontFamily: "sans-serif"
  label:
    fontFamily: "sans-serif"
rounded:
  xs: "6px"
  sm: "8px"
  md: "10px"
  lg: "12px"
spacing:
  xxs: "2px"
  xs: "4px"
  sm: "6px"
  md: "8px"
  lg: "10px"
  xl: "12px"
  2xl: "16px"
  3xl: "20px"
  4xl: "24px"
  5xl: "28px"
components:
  primary-button:
    backgroundColor: "{colors.ink}"
    textColor: "{colors.paper}"
    rounded: "{rounded.sm}"
    padding: "12px 20px"
  outlined-button:
    backgroundColor: "transparent"
    textColor: "{colors.ink}"
    rounded: "{rounded.sm}"
    padding: "12px 20px"
  input-field:
    textColor: "{colors.ink}"
    rounded: "{rounded.xs}"
  paper-tabs:
    textColor: "{colors.ink}"
  bottom-navigation:
    backgroundColor: "{colors.paper-surface}"
    textColor: "{colors.ink}"
  discover-banner:
    backgroundColor: "{colors.player-black}"
    textColor: "#FFFFFF"
    rounded: "{rounded.lg}"
  discover-card:
    backgroundColor: "{colors.paper-variant}"
    rounded: "{rounded.md}"
  poster-card:
    backgroundColor: "{colors.paper-variant}"
    rounded: "{rounded.md}"
    width: "132px"
  detail-poster:
    rounded: "{rounded.md}"
    width: "112px"
    height: "168px"
  rating-badge:
    backgroundColor: "{colors.rating-scrim}"
    textColor: "#FFFFFF"
    rounded: "{rounded.xs}"
    padding: "2px 6px"
  player-top-bar:
    backgroundColor: "{colors.player-scrim}"
    textColor: "#FFFFFF"
    padding: "2px 4px"
  player-bottom-panel:
    backgroundColor: "{colors.player-panel}"
    textColor: "#FFFFFF"
    padding: "8px 10px"
  error-card:
    backgroundColor: "{colors.paper-surface}"
    textColor: "{colors.error-light}"
    rounded: "{rounded.md}"
  dialog-sheet:
    backgroundColor: "{colors.paper-container-high}"
    textColor: "{colors.ink}"
    rounded: "{rounded.lg}"
  source-picker:
    backgroundColor: "{colors.paper-container-high}"
    textColor: "{colors.ink}"
    rounded: "{rounded.lg}"
  source-picker-current:
    backgroundColor: "{colors.paper-container-highest}"
    textColor: "{colors.ink}"
    rounded: "{rounded.md}"
  startup:
    backgroundColor: "{colors.paper}"
    textColor: "{colors.ink}"
---

# Design System: LibreTV Mobile

## Overview
**Creative North Star: "The Paper Cinema / 素纸放映室"**

LibreTV Mobile 把“找片”当作翻阅一份纸上影单，把“看片”当作走进一间黑暗放映室。内容页面停留在纸白底色上：墨黑文字、衬线标题、细分隔线，封面与海报是主要的色彩来源；一旦进入播放器，整屏切换为纯黑影院，白色控件浮在视频之上。两种场域泾渭分明，读者在“阅读片单”与“观看影片”之间切换。

视觉语言保持克制的编辑感：层级来自衬线/无衬线的字体分工、纸切般的控件几何、暖纸容器色阶与细线分区，而不是阴影、渐变或彩色卡片墙。纸白主题为默认，墨黑主题是同等完整的深色方案，二者通过对应的纸/墨 token 成对切换；危险与错误只用警示红点出。

**Key Characteristics:**
- 纸白底 + 墨黑字的编辑式内容页面，封面/海报提供画面色彩
- 所有标题级角色（display–titleSmall）使用衬线；正文、标签与按钮使用无衬线
- Material 3 容器、菜单、弹窗与导航使用完整暖纸色阶，不回退到默认冷紫容器色
- 纸切几何：动作按钮 8dp、输入/菜单 6dp、卡片/海报 10dp、弹窗/轮播 12dp
- 平面细线分层，无自定义阴影
- 纯黑全屏播放器 + 半透明黑控制条与白色控件
- 单色墨印：错误红只做警示；支持纸上影单、墨黑与跟随系统三个主题选项

## Colors
单色墨印的纸/墨双主题：纸白是内容页的底色，墨黑承载文字与主操作，灰线负责分区；暖纸容器色阶让卡片、菜单、弹窗与导航指示器融入同一张纸。播放器切回纯黑与白色控制层，红色只做警示。

### Primary
- **墨黑 Ink** (#111111): 纸白主题的 primary、主要文字色与填充按钮背景；也用于选中的 PaperTabs 下划线与选中态片单按钮。
- **纸白 Paper** (#F4F1E8): 纸白主题页面背景，同时作为墨黑主色上的反色文字色（填充按钮文字、onPrimary）。
- **纸切容器 Paper Containers**：primaryContainer 与 secondaryContainer 使用纸影 #E7E3D9，onPrimaryContainer/onSecondaryContainer 使用墨黑，服务于底部导航指示器、选中态与主题容器。
- **暗色主色 Ink Text** (#F3F1EA): 墨黑主题的 primary、onBackground 与 onSurface，用于深色底上的正文、图标与按钮。

### Neutral
- **纸面 Paper Surface** (#FBFAF6): 纸白主题的 surface、surfaceContainerLowest 与 surfaceBright，用于底部导航容器、卡片与输入底色。
- **纸灰 Paper Muted** (#686868): 纸白主题的次要文字、说明、元信息与未选中 tab 文本。
- **纸线 Paper Line** (#C8C4BA): 纸白主题的 outline、分隔线、未选中轮播指示点与描边按钮边框。
- **纸影 Paper Variant** (#E7E3D9): 封面/海报占位底色、片名首字兜底底色与选中容器（surfaceVariant）。
- **暖纸容器阶 Paper Containers**：surfaceContainerLow #F8F5EE、surfaceContainer #F2EFE6、surfaceContainerHigh #ECE8DE、surfaceContainerHighest #E5E1D6、surfaceDim #E9E5DB、outlineVariant #DDD9CF；用于菜单、对话框、卡片、列表分隔与层叠层次，避免 M3 默认冷紫表面。
- **纸墨辅助色**：tertiary #5F5C54 与 tertiaryContainer #E3DFD5 为暖中性强调；errorContainer #F6DEDB 用于错误容器底色。
- **暗色底组 Ink Surfaces**: 墨黑主题页面背景 #0B0B0B、surface #141414、surfaceVariant #20201D、outline #2D2D2A、次要文字 #A6A39B，对应纸白主题的纸白/纸面/纸影/纸线/纸灰。
- **暗色容器阶 Ink Containers**：surfaceContainerLowest #080808、Low #111110、Container #171715、High #1F1E1B、Highest #272622、surfaceBright #32312D、outlineVariant #3A3935；tertiary #CFCABC、tertiaryContainer #3B3833、errorContainer #93000A。
- **播放器遮罩**: 顶部控制层使用自上而下从 0.78 黑渐隐到透明的线性遮罩，底部控制层从透明渐入 0.9 黑；评分角标使用 0.65–0.68 黑；Banner 使用自下而上 0.06 → 0.24 → 0.64 → 0.90 的可读性渐变遮罩。
- **播放器层次**: 控制层次要文字为白色 0.8（#CCFFFFFF），自绘进度条未缓冲轨道为白色 0.26、缓冲段为白色 0.42、已播段与圆形滑块为纯白，时间与主图标为纯白；继续观看进度条使用白色前景与 0.5 黑轨道。

### Error
- **警示红 Error** (#B3261E): 纸白主题的错误文案、HTTP 明文安全警告与失败提示；onError 为白色，errorContainer #F6DEDB 配 onErrorContainer #410E0B。
- **暗色警示红** (#FFB4AB): 墨黑主题的错误色；onError #690005，errorContainer #93000A 配 onErrorContainer #FFDAD6。

### Named Rules
**The Ink-on-Paper Rule.** 内容界面只使用纸/墨两族颜色与警示红；正文、标题和主操作由墨黑或纸白表达，封面与海报是内容页唯一的多彩色源。

**The Error-Only Red Rule.** 错误红只用于错误消息、危险提示与 HTTP 警告，不用于装饰、选中态或普通按钮。

**The Warm-Container Rule.** 所有 Material 3 容器、菜单、弹窗、导航指示与卡片都使用纸/墨容器色阶；不向默认冷紫容器色回退，也不用彩色渐变制造层次。

## Typography
**Display / Body / Label Fonts:** 衬线（serif）用于 displayLarge 到 titleSmall 的全部标题级角色，系统无衬线（sans-serif）用于 bodyLarge 及以下正文、标签与控件。字号、字重、行距与字距继承 Material 3 `Typography()` 默认 type scale，仅覆盖 `fontFamily`。

### Hierarchy
- **Display** (serif, displayLarge/Medium/Small): 保留的展示级角色，当前页面未直接使用。
- **Headline** (serif): 页面标题。PaperScaffold 标题使用 headlineMedium，详情页影片标题使用 headlineSmall；首页与“我的”页标题均使用 headlineMedium（“影视”与“我的”），“我的”页不再使用服务器域名刊头。
- **Title** (serif, titleLarge/Medium/Small): 分区标题、弹窗标题、卡片标题与列表项标题。PaperSectionHeader 与对话框标题使用 titleLarge；详情小节、Live 频道、片源名称与海报卡/历史条目标题使用 titleMedium 或 titleSmall。
- **Body** (sans-serif): 正文与元信息。主要说明用 bodyMedium，紧凑元信息用 bodySmall，长文本与输入内容用 bodyLarge。
- **Label** (sans-serif): 按钮、标签、序号与状态信息，常用 labelLarge/labelMedium/labelSmall；PaperTabs 标签用 labelLarge（选中 SemiBold，未选中 Normal），序号与时间用 labelMedium。
- **Measure**: 卡片标题与列表行标题最多 2 行、超出省略；元信息通常 1–2 行；不在正文里手写固定字号。

### Named Rules
**The Serif Title Rule.** 所有标题级角色（display 到 titleSmall）使用衬线字体；正文、说明、标签和按钮一律使用无衬线字体。

**The Scale-Not-Size Rule.** 字号与行高沿用 Material 3 type scale 的角色映射，不逐屏手写字号；层级通过字体角色与颜色区分。

## Layout
手机优先的单栏结构；窗口宽度 ≥600dp（横屏/平板）时导航改为左侧 NavigationRail、内容区最多 840dp 居中，不做双栏 master-detail。

- **页面框架**: `PaperScaffold` 由顶栏与内容区组成。顶栏横向内边距 20dp、纵向 18dp，标题与副标题间距 5dp，底部以 1dp `outline` 细分隔线收口；内容填满剩余高度。系统窗口 inset 由外层 `MainAppShell` 统一消费（`consumeWindowInsets`），内层 `PaperScaffold` 不重复留白；切换页面使用 160–220ms 的淡出/淡入过渡。窗口宽度 ≥600dp（横屏/平板）时 `MainAppShell` 将底部导航切换为左侧 `NavigationRail`：surface 底从屏幕顶部（状态栏之后）延伸到底部、右侧 1dp `outline` 竖分隔线、同样的暖纸选中指示与文字标签，rail 自行处理垂直/起始安全区；内容区最多 840dp 居中，其余宽度留纸面底色。
- **影院色板**: 图片/视频之上的固定黑白与墨色集中在 `ui/CinemaPalette.kt`（`Scrim`、`OnScrim`、`OnScrimSecondary`、`OnScrimMuted`、`OnScrimDisabled`、`OnScrimControl`、`OnScrimControlOutline`、`TrackBase`、`TrackBuffered`、`RatingScrim`、`CtaSurface`、`CtaContent`、`BannerScrim*`、`PlayerScrim*`、`ScrimBottom`），不随纸上/墨黑主题翻转；组件不得散落硬编码 `Color.White` / `Color.Black`。
- **内容边距**: 影视页与番剧专区网格左右 16dp、上下 12dp；详情/我的/设置/番剧详情/找片源列表左右 20dp；搜索页左右 12dp；播放器控件覆盖层四周 12dp。
- **节奏**: 区块之间 16–18dp，列表项之间 8–12dp，按钮/标签之间 8dp，紧凑元信息之间 2–6dp。
- **影视页**: `PaperScaffold` 标题“影视”，副标题为当天日期（`todayLabel()`，不再显示服务器地址）；自适应多列海报网格（`LazyVerticalGrid` `GridCells.Adaptive(100.dp)`：360dp 屏幕三列、320dp 窄屏两列），列距 12dp、行距 18dp；顶部 16:9 轮播横跨整行（高度上限 260dp，且不超过窗口可用高度的 42%；宽屏时保持全宽按 16:9 裁剪），轮播每 5 秒自动切换；下方海报保持 2:3 比例。来源标签为“豆瓣热门 / 豆瓣榜单”；来源标签下方默认只显示当前筛选摘要与带图标的“筛选”按钮；展开后各筛选组以可换行的 `PaperTabFlow` 呈现，并通过展开动画出现，不把选项隐藏在横向滚动里。
- **番剧专区 · 分类（默认）**: `PaperScaffold` “番剧” + “类型浏览 · 资料来自 Bangumi”副标题与右上“刷新”；自适应多列 `LazyVerticalGrid`（`GridCells.Adaptive(100.dp)`，列距 12dp、行距 18dp）；顶部模式标签为 `PaperTabs` “分类 / 当季放送”，类型筛选为可横向滚动的 `PaperFilterChips`（“全部 / 热血 / 奇幻 / …”，选中墨底纸白字）；分区标题为“全部番剧 · 按热门 / {类型} · 按热门”，右侧“共 N 部”；卡片网格按热门排序，滚动接近底部自动加载下一页，尾部依次可显示“正在加载更多… / 错误条 + 重试 / 已显示全部 N 部 / 加载更多”按钮；刷新失败但已有数据时保留卡片，并在类型标签下显示“刷新失败：…，当前显示上次结果”+“重试”；无数据给“没有找到这类番剧”+“刷新”；页尾标注“番剧资料来自 Bangumi 番组计划，仅供检索参考，不代表片源可用。”
- **番剧专区 · 当季放送**: 同一 `PaperScaffold` “番剧” + “{季度} · 当季放送”副标题与右上“刷新”；模式标签下为放送表 `PaperFilterChips` “今天 / 周一…周日 / 全部”（横向滚动），下方为“今天更新 · 周X / 周X放送 / 本季全部 · 按评分”分区标题与“N 部”；刷新失败但已有数据时保留列表，并在标签下显示错误条与“重试”；空列表给“没有可显示的番剧”+“刷新”；页尾来源标注同上。两个模式各自保留已加载列表。
- **番剧详情页**: `PaperScaffold` “番剧详情” + 返回；`DetailHero` 顶部为 112×168dp 海报（10dp 圆角 + 1dp 细边）与标题/原名并排，封面以 28% 透明度模糊铺底并在底部渐隐回纸面；元信息（评分、排名、开播日期、放送星期原文、话数中有则显示）为可换行的 `PaperBadge` 纸签；下方整行两个等宽按钮“找片源”（`PaperButton`）与“去搜索页”（`PaperOutlinedButton`），按钮下以 bodySmall 纸灰说明“找片源会用中文名、原名或别名搜索你已启用的片源，看看有没有可播放资源。”；简介小节（标题 titleMedium，长文 6 行截断 + 展开/收起）、别名、标签与来源标注；加载/失败时摘要与操作保持可见。
- **找片源页**: `PaperScaffold` “找片源” + 返回 + 右上“去搜索页”，副标题《番剧名》；加载态显示“正在用「名字」搜索已启用的片源…”、已尝试与将补搜的变体；结果区显示“找到 N 部影片 · M 个来源”、已尝试名字、失败源区与复用搜索分组行（含“命中：中文名/原名/别名”）；空态按是否源级失败区分文案，并给出“重试 / 重试失败源”“换名字再搜”（换行的 `PaperOutlinedButton`）与“去搜索页”；无片源时显示“没有可用片源”空态与“去片源管理”按钮，另有“重试”。
- **详情页**: 顶部 `DetailHero`：全宽封面背板（28% 透明度 + 22dp 模糊，向下渐隐为纸面）+ 112×168dp 海报（10dp 圆角 + 1dp 细边）与垂直居中的影片标题（headlineSmall 衬线）、元信息；其下为全宽 `PaperButton`“播放第 1 集”（带播放图标，无剧集时禁用）；再下为 `PaperCard`“播放来源”区（当前来源 + “换源（N）”按钮与加载/失败/无来源状态）、`PaperCard` 换源失败提示、简介小节（4 行截断，仅实际溢出时显示“展开简介”/“收起”）、每行 4 列的剧集纸切按钮网格与 `PaperCard` 片单区；内容区左右 20dp、区块间距 16dp。
- **我的页**: `PaperScaffold` 标题“我的”+ 右上角文字按钮“设置”（进入设置页的唯一入口，无服务器域名/版本刊头、无“管理”区、无底边栏开关）。单列 `LazyColumn`（左右 20dp、上下 12dp，区块间距 10dp）：① `我的片单` 分区（`PaperSectionHeader`）；为空时以 `PaperCard` 纸面提示卡显示“还没有片单条目，可在影片详情页选择「想看」「在看」或「看完」加入。”且不显示“管理”；有条目时先显示 `bodySmall` 汇总“共 N 部 · 想看 X · 在看 Y · 看完 Z”，其下为等宽四格 `WatchlistStatusFilter`（全部/想看/在看/看完，每格显示数量与 `selected` 语义，选中格 `secondaryContainer` 暖纸底、未选透明），再下方为横向 `WatchlistCard` 行（宽 152dp 纸面卡片：2:3 封面 + 状态纸签 + 片名 + 年份/进度说明；在看且匹配历史时显示“第 N 集 · 已看 X%”与 3dp 进度条，点击按片名搜索）；筛选无结果时显示纸面提示卡；右上“管理”打开“管理片单”底部弹窗；② `继续观看` 分区（仅当存在可续播条目时显示）横向 `PosterCard` 行，副标题“第 N 集 · 剩余 …”，带进度条，点击续播；③ `播放历史` 单行入口（`PaperListRow`：标题 + 摘要，trailing“查看全部”），摘要为“N 条记录 · 最近：片名”，加载中显示“正在读取播放记录…”，无记录显示“还没有观看记录”；点击打开播放历史底部弹窗；④ 页尾细线 + `bodySmall` 纸灰的非官方/GPL 声明。
- **列表行**: 可选 28dp 宽序号列，标题与元信息上下排列，行内纵向 12dp；底部 1dp 分隔线为 outline 65% 透明度。
- **二级页顶栏**: 详情、片源管理、设置、直播源统一使用 `PaperScaffold` 的 `leading` 返回槽位，标题为 headlineMedium 衬线并带 heading 语义，底部分隔线与顶级页一致。
- **底部导航**: 固定在底部 `NavigationBar`，上沿一条 1dp outline 细线；容器纸面、无 tonal elevation，选中项使用实心图标、secondaryContainer 指示器与 SemiBold 标签；标签为影视、番剧、搜索、可选直播、我的；番剧使用 `Tv` 实心/描边图标；直播入口默认隐藏，由“设置 → 底边栏 → 显示直播入口”控制（开启时 5 项；关闭时保留影视、番剧、搜索、我的）。内部路由/枚举仍使用 `DISCOVER` / `discover`，仅用户可见文案为“影视”。导航栏使用 `WindowInsets.safeDrawing.only(Horizontal + Bottom)`：输入法弹出时整体上移到键盘上方，搜索页仍可直接点击“影视”等入口切回并自动收起键盘。
- **启动页**: 已有服务器地址与会话时，启动只显示纸/墨底色的品牌页（不出现连接表单）：居中 `LibreTV Mobile`（headlineMedium 衬线，带 heading 语义）→ 32dp 细线 → `素纸放映室`（labelMedium 纸灰），下方 20dp 环形进度与 `正在进入…`（bodySmall 纸灰）。校验最多等待 2 秒；通过后直达影视页，无会话/失效进入连接页，超时或离线则先进入影视页并由页面错误态处理；旋转不重新出现。
- **弹窗与底部面板**: 剧集/频道使用 Material `Dialog` + 暖纸容器色，列表最大高度 420dp（320dp 窄屏/大字体待真机）；来源选择、播放历史与“管理片单”共用同一个 Material `ModalBottomSheet` 几何（顶部 12dp 圆角、暖纸/墨黑容器、最大宽度 560dp、0.6 黑色遮罩、32×3dp 拖拽把手），标题 titleLarge 衬线（带 heading 语义）；整个面板内容区可滚动，高度上限为窗口高度的 78%（200–620dp），短横屏、大字体与长列表都不裁切内容。剧集网格自适应 64dp 最小列宽、8dp 间距。
- **设置页**: `PaperScaffold` “设置” + 返回；单列 `verticalScroll` `Column`（内边距 20dp、卡片间距 16dp），依次为 **服务器连接**（地址、“LibreTV 版本 · App 版本”、API 能力“影视默认 / 直播源 / 订阅”、HTTP 警示）→ **数据源**（等宽 `PaperOutlinedButton`“点播片源”/“直播源”）→ **主题**（`PaperTabs` 纸上影单/墨黑/跟随系统）→ **底边栏**（“显示直播入口”整行可点的 `Switch`，说明“开启后底边栏额外出现“直播”；关闭后保留影视、番剧、搜索和我的。”）→ **播放**（两个开关行之间 1dp 细分隔线）→ **本地数据** → **诊断与更新** → **关于与许可** → **账户**（说明 + 错误色描边退出登录按钮）。所有分组统一使用 `PaperCard` 纸面卡片（surfaceContainerLow、10dp 圆角、1dp outlineVariant 细边、无阴影）。
- **播放器**: 全屏 `Box` 纯黑；顶部与底部控制条分别贴近上下边缘，视频区域按画面比例模式居中或填满；播放中控制层 3 秒无操作自动隐藏。

## Elevation & Depth
界面是平面的：代码中没有自定义 `shadow` 或 elevation。层级由纸白/纸面/暖纸容器色阶的底色差、墨色文字层级和 1dp 细分隔线表达；对话框、下拉菜单与卡片使用覆盖全部角色的暖纸容器色而非 Material 默认冷紫表面。播放器不使用投影或模糊，而以两级半透明黑遮罩把控件从视频画面上托起。

**Shadow Vocabulary:** 无自定义阴影（none）。

**The Flat Paper Rule.** 内容页不使用自定义阴影；层级靠纸白/纸面/容器底色差、文字层级与 1dp 细分隔线表达，每个分区由标题或水平细线分隔。

**The Cinema Black Rule.** 播放器整页纯黑满屏，控制层以半透明黑遮罩叠在视频上；播放器内不使用纸张底色。

## Shapes
圆角克制在 6–12dp，并按控件层级固定：输入框/菜单/评分角标 6dp（extraSmall），纸切动作按钮与搜索按钮 8dp（small），卡片/海报/剧集格/详情封面 10dp（medium），弹窗/底部面板/轮播容器 12dp（large/extraLarge）。图片容器统一裁剪，封面按 2:3、Banner 按 16:9 裁切。圆形只用于轮播指示点与开关；底部导航的胶囊指示器沿用 Material 3 平台约定。

**The Soft-Corner Rule.** 纸面控件只取 6–12dp 的克制档位；按钮使用 8dp 纸切圆角而非全圆角药丸，圆形只用于轮播指示点、开关与平台导航指示器。

## Components
**PaperScaffold（页面框架）** — 编辑页头加细线收口。顶栏为标题（headlineMedium 衬线，带 `heading()` 语义）+ 可选副标题（bodyMedium 纸灰）+ 可选前置/动作插槽，底部 1dp `outline` 分隔；内容直接承接在分隔线下，背景为页面底色。二级页面用 `leading` 放“返回”并复用同一顶栏。

**Startup（启动页）** — 回访且已有服务器地址与会话时的全屏品牌过渡，使用纸/墨页面底色；内容为居中 `LibreTV Mobile`（headlineMedium 衬线）、32dp 1dp 细线、`素纸放映室`（labelMedium 纸灰）、20dp 环形进度与 `正在进入…`（bodySmall 纸灰），不包含服务器地址或密码输入。只在校验已保存会话期间出现（最多 2 秒），避免每次启动先闪出连接表单；首次使用、无会话或登录失效仍进入 `SetupScreen`。

**PaperSectionHeader（分区标题）** — 列表页的章节起手式。左侧可选序号（labelMedium 纸灰），标题用 titleLarge 衬线并占据剩余宽度（带 `heading()` 语义），右侧放 TextButton 动作（如“清空”“管理”“刷新”）；上下 12dp 留白。

**PaperListRow（列表行）** — 播放历史入口、片源与设置列表的标准行。标题（titleMedium 衬线，最多 2 行省略）在上、元信息（bodySmall 纸灰，最多 2 行省略）在下，可选 28dp 序号列与右侧文字动作；整行可点击时合并语义，底部 1dp 分隔线为 outline 65%。

**PaperTabs（文本标签）** — 无胶囊的编辑式标签栏。横向滚动，标签为 TextButton + labelLarge，并暴露 selected 语义；选中态文字为 SemiBold 墨色并在下方显示 28×2dp 墨色短线，未选中为 Normal 纸灰；间距 4dp。用于影视页来源、番剧专区模式（分类/当季放送）、设置页主题、直播分组等。可换行的 `PaperTabFlow` 共用同一标签样式，用于展开后的筛选组，确保全部选项可见。`PaperFilterChips` 是同一系统里的纸切筛选标签：横向滚动、48dp 触控高度、8dp 圆角，选中项墨底纸白字 SemiBold，未选项 1dp outlineVariant 细边透明底；语义为筛选控件（`Role.Checkbox` + selected），用于番剧类型（全部/热血/…）与当季放送表（今天/周一…周日/全部）等密集可选项。

**PaperButton / PaperOutlinedButton（纸切动作）** — 全应用动作按钮的统一入口。`PaperButton` 使用墨黑/主题 primary 底与 onPrimary 字，`PaperOutlinedButton` 使用 1dp outline 线与 primary 字（破坏性动作传 error 色）；二者均为 8dp 纸切圆角、横向 20dp/纵向 12dp 内边距（剧集格等密集场景可传 8dp），视觉高度 44dp，保留 48dp 触控目标。不再使用 Material 默认全圆角药丸按钮。搜索框“搜索”、片源对话框确认、设置退出登录、播放器剧集格与来源切换、空态/错误重试均使用它们。

**PaperCard（纸面卡片） / PaperBadge（纸签）** — `PaperCard` 是内容小模块的平面容器：`surfaceContainerLow` 底、10dp 圆角、1dp `outlineVariant` 细边、默认 16dp 内边距、无阴影，用于设置分组、片源/直播源行、搜索最近记录/结果/失败源、片单空态与详情提示；不使用嵌套卡片。`PaperBadge` 是 labelSmall 的小标签，6dp 纸切圆角、横向 8dp/纵向 3dp 内边距：Neutral 用 surfaceContainerHighest 底与纸灰字，Ink 用墨黑底/纸白字表示当前片单状态，Error 用 errorContainer 底与 onErrorContainer 字表示失败健康状态；来源标注、健康状态与直播分组使用它。

**Inputs & Search（输入与搜索）** — `OutlinedTextField` 使用 6dp 圆角与 outline 发丝边；服务器地址、访问密码、搜索片名带无描述装饰图标（Language / Lock / Search），搜索主操作是紧凑的 `PaperButton`。错误/警示文案用 bodySmall 并可为警示红。

**状态组件（Loading / Empty / Error）** — 全应用统一使用 `PaperLoadingState`（24dp 环形进度 + bodyMedium 纸灰说明）、`PaperEmptyState`（28×2dp 墨色短线引出的 titleMedium 衬线标题 + bodyMedium 纸灰说明 + 可选 `PaperOutlinedButton` 动作）与 `PaperErrorState`（纸面卡片内警示红文案 + `PaperOutlinedButton` 重试按钮，1dp 35% 警示红边）；旧 `ErrorState`/`LoadingState` 已移除。空态与错误都必须给出下一步文字或动作，设置加载失败同样提供“重试”。

**DiscoverBanner（影视页轮播）** — 16:9 圆角 12dp 的 pager；封面只加载一次并铺满，叠自下而上的可读性渐变遮罩（0.06 → 0.24 → 0.64 → 0.90 黑）让封面画面保持可见；内容贴底左对齐：labelMedium 白色 86% 的类型/评分元信息、白色 titleLarge 衬线标题、白底墨字的 8dp 纸切“搜索片源 ›”填充按钮（labelLarge SemiBold）；下方居中指示器为 6×4dp 未选中圆角点与 16×4dp 墨色选中短条。整张卡片是一个合并语义的可点击目标（Button 角色、onClickLabel“搜索片源”），不再嵌套第二个按钮；标题/元信息/CTA/遮罩颜色取自 `CinemaPalette`。

**DiscoverCard（影视页海报卡）** — 自适应多列网格（360dp 三列）中的 2:3 海报卡：纸面占位 + 10dp 圆角 + 1dp outlineVariant 细边；右上角 0.68 黑底评分角标（6dp 圆角、白色星形图标 + labelSmall 白字）；下方标题 titleSmall 衬线（最多 2 行）与 bodySmall 纸灰元信息（类型 · 评分）。整卡可点击（Button 角色、onClickLabel“搜索片名”，合并语义），封面为装饰图（contentDescription 为空，片名由合并语义中的标题文本播报）并按片名搜索，始终写明“点击按片名搜索片源”（带搜索图标提示行）。

**AnimeCard（番剧卡片）** — 自适应多列网格（360dp 三列）中的 2:3 卡片：封面（10dp 圆角、纸面占位与片名首字兜底、1dp outlineVariant 细边）+ 右上 0.68 黑底评分角标（6dp 圆角、白色星形图标 + labelSmall 白字，无评分不显示）；下方中文名 titleSmall 衬线（最多 2 行）、原名（bodySmall 纸灰，仅在与中文名不同时显示）与元信息（bodySmall 纸灰：当季放送卡为“周X · 开播日期”，分类卡为“类型1 · 类型2 · 开播日期”，缺失的片段省略）。整卡可点击（Button 角色、onClickLabel“查看番剧详情”，合并语义、`testTag("anime-card")`），封面为装饰图（contentDescription 为空，片名由标题文本播报），点击进入番剧详情，不直接播放。

**SearchGroupRow / FailureRow（搜索分组与失败源行）** — 搜索页与找片源页共用。分组行使用 `PaperCard`（12dp 内边距，整卡可点并合并语义）：76×108dp 封面（8dp 圆角）+ 片名（titleMedium 最多 2 行）+ 年份/类型 + “N 个来源”（找片源页追加“ · 命中：中文名/原名/别名”）+ 备注。搜索页最近记录集中在 `PaperCard` 内（历史图标 + 纸面文字行 + 单条删除与“清空”），失败源汇总为 `PaperCard` 提示卡（titleSmall 警示红标题、来源名/原因的 `FailureRow` 与行尾“重试失败源”），并和结果列表一起滚动。

**PosterCard（继续观看卡）** — 宽 132dp 的 2:3 封面卡，10dp 圆角裁剪；底部叠 3dp 进度条（白色进度 + 0.5 黑轨道），标题 titleMedium 衬线，可选副标题 bodySmall 纸灰位于海报下方；用于“我的”页“继续观看”（副标题为“第 N 集 · 剩余 …”）及继续观看横向行。

**WatchlistCard / WatchlistStatusFilter（片单卡与状态筛选）** — `WatchlistCard` 是 152dp 宽的 `PaperCard` 内容卡（8dp 内边距）：2:3 封面（8dp 圆角）左上叠状态纸签——“想看/看完”为纸白底墨字 + 55% outline 细边，“在看”为墨底纸白字；下方为片名（titleMedium 最多 2 行）、`bodySmall` 纸灰说明（年份；“在看”匹配历史时为“年份 · 第 N 集 · 已看 X%”，无历史时为“年份 · 准备继续看”，否则“按片名找片源”）；在看且历史进度 >0 时底部显示 3dp 墨色进度条。卡片以 `Button` 角色、`onClickLabel`“按片名搜索片源”点击；状态纸签暴露 contentDescription“片单状态：想看/在看/看完”。`WatchlistStatusFilter` 是等宽四格纸切标签（四格 `weight(1f)`、间距 4dp、8dp 圆角、纵向 8dp）：每格上下两行（labelLarge 名称 + labelSmall 数量），选中格用 `secondaryContainer` 底与 SemiBold 字并暴露 `selected`、`Role.Tab`，contentDescription 为“筛选{名称}片单，共 N 部”；用于“我的”片单区与“管理片单”弹窗。

**Detail（详情页）** — `PaperScaffold` “资源详情”顶栏；顶部为 `DetailHero`：全宽封面背板（封面 28% 透明度 + 22dp 模糊后叠加纸面渐变遮罩，底部完全渐隐回纸面）+ 112×168dp 海报（10dp 圆角、1dp outlineVariant 细边）与垂直居中的影片标题（headlineSmall 衬线）和元信息（bodySmall 纸灰）；随后是全宽 `PaperButton`“播放第 1 集”（带 PlayArrow 图标，无剧集时禁用）。其下为 `PaperCard`“播放来源”区：左侧 labelMedium 纸灰“播放来源”+ titleMedium 衬线来源名，其他来源就绪时右侧提供 `PaperOutlinedButton`“换源（N）”，加载中、失败重试与“暂无可换来源”在同一卡片给出状态；换源失败提示使用 `PaperCard`；简介是 4 行截断的独立小节（“展开简介”/“收起”仅在文本实际溢出或已展开时出现）；剧集为每行 4 列的 `PaperOutlinedButton` 惰性网格（标题“剧集（N）”）；片单区是一张 `PaperCard`：标题行左侧为 20dp 书签图标（已在片单为实心墨色，否则描边纸灰）+“片单”titleMedium，右侧为当前状态 `PaperBadge` 墨色纸签“已在片单：想看/在看/看完”；下方附“想看、在看或看完，随时可以调整。”说明，三个状态按钮在 `Row` 中等宽排列（`weight(1f)`，`PaperButton` 高亮当前项，其余 `PaperOutlinedButton`）并暴露 selected 语义；已在片单时按钮下方右对齐“移出片单”TextButton。

**Dialog / Sheet（弹窗与选择面板）** — 剧集面板与频道面板为 Material `Dialog` + `Card`，表面使用暖纸容器色；标题 titleLarge 衬线，内容区 padding 16dp、项目间距 12dp；列表行 8dp 横向内边距、12dp 纵向内边距、点击态与语义描述；当前项以文字标注或高亮。`ConfirmDialog` 标题为 titleLarge 衬线，用于删除/清空等破坏性操作（“删除播放记录”“清空播放记录”“退出登录”等）。“管理片单”与播放历史、来源选择共用 `ModalBottomSheet`：标题 titleLarge 衬线 + `bodySmall` 计数（testTag `watchlist-sheet-summary`）+ “关闭”；下方为与“我的”页一致的 `WatchlistStatusFilter` 四格筛选条；条目行上方为 64×96dp 封面（8dp 圆角）+ 片名所在行（标题 titleMedium + 行尾带删除图标与“移除”文字的紧凑 TextButton，contentDescription“移除 片名”）+ 年份/当前状态（在看带“第 N 集”与 3dp 进度条）；下方为整行三个等宽状态按钮（当前状态实心高亮，contentDescription 为“将 片名 设为 状态”）；空列表显示“片单已清空”，筛选无结果显示“还没有「状态」的片目”。

**HistorySheet（播放历史底部弹窗）** — 与 SourcePicker 同一 `ModalBottomSheet` 几何（顶部 12dp 圆角、`surfaceContainerHigh`、最大宽度 560dp、0.6 黑色遮罩、32×3dp 把手，`skipPartiallyExpanded = true`），整块内容可滚动、高度上限为窗口 78%（200–620dp）。内容顺序：标题行“播放历史”（titleLarge 衬线，heading 语义）+ 记录数（bodySmall 纸灰；加载中为“正在读取…”，否则“N 条记录”）+ `TextButton`“清空”（加载中或空列表禁用）与“关闭”；下方 1dp `outlineVariant` 分隔线；内容区按状态显示 `PaperLoadingState`“正在读取观看记录…”、`PaperEmptyState`（“还没有播放记录” / “去影视页找一部，播放后会自动记录在这里。”）或历史列表。列表行：56×84dp 封面（6dp 圆角）+ 片名（titleSmall，最多 2 行）+“第 N 集 · 剩余 …”（bodySmall 纸灰）+ 3dp 进度条 + 右侧 `Delete` 图标按钮（contentDescription“删除 片名”），行纵向 10dp、行间 1dp `outlineVariant`；点击行续播，删除/清空均弹出 `ConfirmDialog`（“删除播放记录”/“删除”，“清空播放记录”/“清空记录”）；可通过“关闭”、返回键、遮罩与下拉关闭。

**SourcePicker（来源选择面板）** — 详情页与播放器共用的 Material `ModalBottomSheet`。顶部为 32×3dp 细线拖拽把手；面板内容整体上下滚动，高度上限为窗口的 78%（200–620dp），短横屏、大字体和长列表都不裁切；遮罩、返回与拖拽始终可关闭。内容顺序：标题“选择播放来源”（titleLarge 衬线，带 heading 语义）+ 影片名（bodyMedium 纸灰）+ “关闭” → 查找/切换错误提示（`errorContainer`、liveRegion，出现时自动滚回可见位置）→ “当前来源”块（`surfaceContainerHighest` 底 + 1dp `primary` 边、10dp 圆角；labelMedium“当前来源” + titleMedium 衬线来源名 + bodySmall 元信息/当前剧集）→ “其他来源（N）”分区（titleMedium 衬线）与平铺行：来源名 titleMedium 衬线、年份/备注 bodySmall 纸灰、右侧“切换”labelLarge 主色，行间 1dp `outlineVariant` 细线，行高 ≥56dp，整行合并语义并以 `onClickLabel` 声明“切换到来源 X”；当前来源不重复出现在列表中。查找中显示“正在查找其他来源…”；查找失败显示错误条与“重试”；完成但无其他来源显示“暂无可换来源”与“重新查找来源”；切换中锁定其他行并在目标行显示 16dp 进度环 + “切换中”，同时以 stateDescription 告知读屏。播放器内可附加“换源后保持当前选集…”的说明。面板本身使用 `surfaceContainerHigh`、0dp tonal elevation、无自定义阴影；当前块与行内不做嵌套卡片。

**Player 控制层（VodControls / LiveControls）** — 覆盖在纯黑画面上的全宽影院控制层：顶部为自上而下 0.78 黑渐隐到透明的线性遮罩（横向 12dp 内边距），含白色“返回” TextButton、白色 titleMedium 衬线标题，标题下方以 labelSmall 0.8 白色显示“当前来源 · 画质”，VOD 右侧始终提供白色“换源”文字按钮（contentDescription“切换播放来源”；无预载其他来源时打开面板后按片名查找）；直播在标题右端显示半透明白色“直播”纸签。画面中央是传输控制簇：48dp 上/下一集图标按钮（contentDescription“上一集/下一集”，不可用时 0.35 白）夹着 64dp 半透明圆形播放/暂停按钮（contentDescription“播放/暂停”）。底部为透明渐入 0.9 黑的全宽遮罩：自绘 `PlayerSeekBar`（48dp 触控带、10dp 左右内边距；4dp 连续轨道三层次：未缓冲白色 0.26、缓冲白色 0.42、已播纯白，圆形白色滑块 7dp 半径；支持点按与横向拖动，暴露“播放进度”语义与 ProgressBarRangeInfo/setProgress），下方时间行（等宽数字，左当前时间/右总时长），操作行左侧“选集 N/M”，右侧成组排列倍速、画面比例与“更多”菜单（旋转、小窗，按需显示“网页兼容播放”）。控制层以淡入淡出切换显示/隐藏；倍速/画面比例/更多菜单或来源面板展开期间通过交互保持状态暂停自动隐藏；错误卡片显示时手势层不接收播放手势。进度条拖动被系统手势等中断时取消本次拖动（不提交被拖位置），时长为 0 时向无障碍服务暴露 disabled 语义；播放器遮罩、文字、控件底与轨道颜色取自 `CinemaPalette`。直播面板额外显示“正在播出 / 接下来”节目文字；错误时显示 `PlayerErrorCard`（暖纸容器卡片、警示红消息、主/次动作按钮与“更多”菜单）。

**NavigationBar（底部导航）** — Material 3 底部导航，上沿 1dp outline 细线、容器为纸面且 tonalElevation 为 0；图标在选中时切换为 Filled，未选中为 Outlined；指示器使用暖纸 secondaryContainer，选中标签 SemiBold；标签为影视/番剧/搜索/可选直播/我的；直播项由偏好控制显隐，非顶级页面不显示底部导航；开启直播时为 5 项，需在 320dp 窄屏验收。`windowInsets` 使用 `WindowInsets.safeDrawing.only(Horizontal + Bottom)`，输入法弹出时底边栏保持在键盘上方，搜索页可直接切回“影视”等一级页。窗口宽度 ≥600dp 时同一组目的地改由左侧 `NavigationRail` 呈现：`NavigationRailItem` 使用相同的 Filled/Outlined 图标、暖纸指示与颜色，surface 容器 + 1dp `outline` 右分隔线，`windowInsets = safeDrawing.only(Vertical + Start)`，底部导航不再显示（见「页面框架」）。

**我的页（Profile）** — 顶栏 `PaperScaffold` 标题“我的”+ 右上角 `TextButton`“设置”；内容只保留个人内容（我的片单 → 继续观看 → 播放历史单行入口 → 页尾声明）。服务器信息、数据源入口与底边栏开关不在此页，统一在设置页；`ProfileViewModel` 只订阅历史与片单，不读取服务器信息或底边栏偏好。片单区显示状态汇总、四格 `WatchlistStatusFilter` 与带状态纸签/在看进度的 `WatchlistCard` 行，空态用 `PaperCard` 提示；“管理”打开 `ModalBottomSheet` 管理的片单（含相同筛选、计数、改状态、移除与在看进度）。播放历史列表不在页内展开，点击单行入口打开 `HistorySheet`。

**关于与许可（Settings）** — 设置页底部提供“关于与许可”卡片：版本号、非官方声明、隐私摘要、GPL-3.0 与 LibreTV/DpadTV 致谢；其下是“账户”区与错误色描边的 `PaperOutlinedButton` 退出登录按钮。

**片源管理 / 直播源 / 直播页** — 列表行统一使用 `PaperCard`（14dp 内边距、8dp 行距）：片源行显示服务端/订阅/手动/直连纸签（有直连订阅归属时叠加“订阅”）、host、HTTP 地址不加密警示（`labelSmall` error 色，紧贴 host 下方）、健康状态纸签（可用=Ink、未知=Neutral、最近失败/不可用=Error）与最近检查/失败详情，手动源提供测试/编辑/删除文字动作，直连源只提供测试/删除（与 MANUAL 合并的直连源隐藏编辑）；空态用 `PaperEmptyState`。直连片源区位于测试行下方、普通片源列表上方：`DirectHeaderCard`（`PaperCard`）标题“直连片源”+“本地直连”Neutral 纸签、说明“兼容 LibreTV 源配置；搜索时由手机直连苹果CMS接口，不经过服务端。”、“导入配置”文字动作（`directBusy` 时禁用并显示“处理中…”）、导入摘要（如“已导入 1 个点播源。”）、空态“还没有直连片源。粘贴 LibreTV 源配置 JSON，或添加订阅链接导入。”；订阅条目以 1dp 分割线与上方隔开，显示订阅名或 host +“订阅”纸签、`host · 点播 N 个 · 上次同步 yyyy-MM-dd HH:mm|尚未同步`（`bodySmall` 纸灰）与“刷新/删除”文字动作（`directBusy` 时禁用）。全部片源为空时空态标题“还没有可用的点播片源”，说明“可以在上方导入直连片源，点击右上角“添加”手动填写 CMS API 地址，或在服务端配置默认片源后刷新。”。删除直连源确认弹窗标题“删除片源”，纯直连文案“将从本机移除「名称」，不影响服务端片源。”，合并来源文案“将移除「名称」的直连来源，不影响其他来源与服务端片源。”；删除订阅确认弹窗标题“删除直连订阅”，文案“将移除订阅「名称或链接」及其导入的直连片源，不影响服务端片源。”。导入弹窗（`Dialog` + `PaperCard`）标题“导入直连片源”，`PaperFilterChips` 切换“粘贴 JSON / 订阅链接”；JSON 模式为带 `testTag("direct-json-input")` 的多行 `OutlinedTextField`（label“LibreTV 源配置 JSON”，placeholder 展示 `sources` 示例），订阅模式为 `testTag("direct-url-input")` 单行输入（label“订阅链接”，placeholder `https://example.com/sources.json`）；底部“取消”与 `PaperButton`（“导入/添加”，提交中“导入中…”）；空白校验与失败原因显示为卡片内 error 色 bodySmall 文案，提交中禁用输入、切换与关闭。直播源行同样带来源纸签、host、EPG 行，手动源以细分隔线隔开“编辑/删除”。直播频道行为平面细线行：44dp 纸面首字方牌（8dp 圆角、1dp 细边）、片名 + 分组纸签、节目单/重试节目单、右侧收藏图标按钮，行底 1dp `outlineVariant` 细线；搜索框带 Search 图标。

**连接页（Setup）** — `PaperScaffold` “连接 LibreTV” + 副标题；会话过期红字提示后，服务器地址、HTTP/HTTPS 说明、可选的访问密码/说明/“更换服务器”放进一张 `PaperCard`；错误/加载沿用统一状态组件，主操作 `PaperButton` 通栏。

**The Thin-Rule Component Rule.** 列表行与页面头部以细分隔线收口；主要操作使用 `PaperButton` 纸切填充按钮，次要操作使用 `PaperOutlinedButton` 或 TextButton，破坏性操作必须经过确认对话框。

## Do's and Don'ts
### Do:
- **Do** 在内容页使用纸白背景、墨黑文字与暖纸容器色阶，让封面与海报承担画面彩色。
- **Do** 所有标题级角色使用衬线，正文、标签与按钮使用无衬线，并沿用 Material 3 type scale 的角色。
- **Do** 主要操作用 `PaperButton`（8dp 纸切填充），次要操作用 `PaperOutlinedButton`/TextButton；删除、清空等操作走 ConfirmDialog。
- **Do** 让 Material 容器、菜单、弹窗、卡片与导航使用完整暖纸色阶，避免任何默认冷紫表面。
- **Do** 空态、加载与错误都给出明确文案和可执行动作（重试、去片源管理、换源等）；同类“无可用点播片源”空态统一用“去片源管理”，片源/直播空态只说“添加直播源”或“在服务端配置默认片源后刷新”，不暴露 `VPS`、`DEFAULT_SOURCES`、`DEFAULT_LIVE_SOURCES` 等内部配置名。
- **Do** 在“我的”与列表页保持编辑式排版：区块标题带动作时左右对齐（“我的片单”+“管理”、播放历史行 +“查看全部”），列表行为“标题 + 元信息”两级；个人内容按“我的片单 → 继续观看 → 播放历史”排序，配置与管理入口（服务器连接、数据源、底边栏开关）收在设置页，不再放在“我的”页。
- **Do** 播放器使用纯黑底、白色图标文字与半透明黑控制条（顶栏 0.65 黑、底部面板 0.67 黑）；菜单展开时保持控制层可见。
- **Do** 来源选择用底部面板：当前来源作为唯一带 1dp 主色细边的容器块，其他来源用带“切换”标签的平铺细线行；查找/切换中或失败时保持面板打开并就地反馈，失败后仍可直接重试；面板整体可滚动以适配短横屏与大字体。
- **Do** 已保存服务器与会话时用品牌启动页过渡并直达影视页，不把连接表单当作回访首屏；无会话、登录失效或首次使用才进入连接/登录页。
- **Do** 为封面与海报提供占位底色与片名首字兜底，图片加载失败时不留空白或裂图；长剧集列表按行惰性渲染，筛选选项用换行标签而非隐藏滚动。
- **Do** 番剧资料标注来源与“仅供检索参考”，找片源标注命中的名字；空态区分“没搜到/可能还没更新”与“源级失败可重试”，不把资料或推荐说成可播放资源。分类页类型标签使用 Bangumi 实际存在的题材标签（`AnimeGenres.filters`），按热门排序；刷新失败保留旧数据并明确标注“当前显示上次结果”。

### Don't:
- **Don't** 使用装饰性渐变、玻璃拟态、彩色卡片墙、霓虹色或大面积投影；只有轮播/详情页封面/播放器控制层这类为可读性或氛围服务的线性渐变遮罩可用。
- **Don't** 把错误红用于普通按钮、选中指示或装饰。
- **Don't** 在内容页使用播放器的纯黑背景或白色控制条样式，也不要把纸张主题带进播放器画面；错误卡片显示时不要让播放手势继续生效。
- **Don't** 为正文、按钮和标签使用衬线字体。
- **Don't** 使用 Material 默认药丸按钮或默认冷紫容器色，也不要在内容区发明超过 12dp 的装饰性圆角或卡片堆叠阴影。
- **Don't** 用颜色或图标替代关键操作的中文文字标签；也不要在“我的”页放服务器域名/版本、“管理”区、底边栏开关或内联历史列表，不要在首页副标题放服务器地址。
