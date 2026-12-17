# 模块 09：前端视觉风格与交互规范（Portal 商城 + Admin/Agent 后台）

> 本文件是当前前端视觉与交互的**最终口径**。与历史任务（如 08）中旧的前端视觉/布局描述冲突时，以本文件为准；业务功能与接口契约仍以对应模块提示词为准。

## 🎯 本切片 Task List

- [ ] Task 1: [前端基础] 维护 `styles/tokens.css` 与 `styles/global.css`，统一全站设计令牌、Element Plus 主题映射、焦点/触控/过渡规则。
- [ ] Task 2: [Portal 布局] PC 顶栏、移动端精简头部与搜索浮层、底部 Tab、分类抽屉、账号中心 `AccountShell`。
- [ ] Task 3: [Portal 商城] 首页/分类/搜索/无限加载、商品详情（规格卡/版本差异表/折叠区/移动购买栏）、购物车、确认订单。
- [ ] Task 4: [Portal 账号] 个人中心、我的订单、我的优惠券、收货地址、消息中心、登录/注册页。
- [ ] Task 5: [Admin] 后台布局、工作台数据呈现、商品/分类/库存/订单/异常/用户/消息页统一风格与表格换行修复。
- [ ] Task 6: [Agent] 任务列表、任务时间线、审批中心、回放页的高信息密度视觉与状态语义。
- [ ] Task 7: [响应式] 375px / 414px 全 Portal 路由验收与修复；Admin/Agent 以 PC 为主、窄屏不破版。

## ⚠️ 执行与交互规则

1. 单步推进；开始前自检“未引入硬禁止项，未越界”。
2. **只改前端**：不改后端、API 契约、数据库、Flyway；不新增 npm 依赖；不做上传/OSS/真实图片；不做小程序/独立 App。
3. 不删除现有功能，不改变登录、角色菜单、购物车、下单、Mock 支付、异常协同、审批、回放、SSE 的业务行为。
4. 不把 Admin/Agent 后台改成 C 端营销风；后台信息密度高、克制、平铺，不做大卡片堆叠。
5. 颜色/圆角/字号/间距/状态色必须使用 `tokens.css` 变量，不新增散落硬编码色值；Element Plus 主题只在全局映射，**禁止**在各页面重复覆盖 `--el-color-primary`。
6. 不显示 `cover-1` 这类后端占位编码：遇到 `^cover[-_\s]?\d+$` 时回退显示分类名/商品信息；真实图片上传功能由后续独立任务实现，不在本规范内。
7. 所有页面切换、悬停、按压动效必须克制，禁止整页位移/缩放/模糊/逐行滑入/轮播/视差；遵循 `prefers-reduced-motion`。
8. 每次输出代码后附带：改动文件清单、可执行验收命令（`cd frontend && npm run build`）、是否越界改动。

## 🎨 设计令牌（`frontend/src/styles/tokens.css`）

### 1. 颜色

| 类别 | 令牌与值 |
| --- | --- |
| 中性底色 | `--color-bg-page: #f5f7f8`；`--color-bg-surface: #ffffff`；`--color-bg-subtle: #f1f4f5`；`--color-bg-hover: #f7fafa` |
| 边框 | `--color-border: #e4e9eb`；`--color-border-strong: #cbd5d8` |
| 文字 | `--color-text-1: #172026`；`--color-text-2: #43505a`；`--color-text-3: #5f6d77`；`--color-text-disabled: #9aa7b0` |
| 占位图 | `--color-placeholder-bg: #edf3f4`；`--color-placeholder-fg: #4b6068` |
| Portal 主色（松石青） | `--portal-brand: #0b7c86`；hover `#08616a`；ink `#07565e`；soft `#e7f6f7`；border `#a9dde2`；focus `rgba(11,124,134,.24)` |
| Admin 主色（克制蓝） | `--admin-accent: #1d4ed8`；hover `#1e40af`；soft `#eff6ff`；border `#bfdbfe`；focus `rgba(29,78,216,.22)` |
| 成功绿 | fg `#15803d` / bg `#f0fdf4` / border `#bbf7d0` |
| 待处理黄 | fg `#b45309` / bg `#fffbeb` / border `#fde68a` |
| 运行/信息蓝 | fg `#1d4ed8` / bg `#eff6ff` / border `#bfdbfe` |
| 异常红 | fg `#b91c1c` / bg `#fef2f2` / border `#fecaca` |
| 中性灰 | fg `#4b5563` / bg `#f3f4f6` / border `#e5e7eb` |

状态语义固定：成功绿、待处理黄、运行中蓝、异常/失败红、取消/下架/已读中性灰。列表、详情、时间线、审批、回放、Portal 订单状态一致。淘汰 `#909399`、`#c0c4cc` 作为正文/说明，淘汰 `#ff5000` 橙色主题。

### 2. 尺寸、字体、圆角、层级

- 圆角：`--radius-xs: 4px`（tag/badge）、`--radius-sm: 8px`（按钮/输入/小菜单）、`--radius-md: 12px`（卡片）、`--radius-lg: 16px`（弹窗/抽屉）、`--radius-pill: 999px`（chip/头像）。
- 间距：4 / 8 / 12 / 16 / 20 / 24 / 32 / 40 / 48 / 64 px（`--space-1` ~ `--space-10`）。
- 字体：`--font-sans: "PingFang SC", "Microsoft YaHei", "Noto Sans SC", system-ui, ...`；字号 12/13/14/15/16/18/20/24/28；正文 14，移动端正文不低于 14、辅助不低于 13；价格/时间/表格数字使用 `font-variant-numeric: tabular-nums`。
- 阴影：`--shadow-sm` 轻浮起；`--shadow-md` 卡片 hover/浮层；焦点使用 3px 主色软环 + 2px `:focus-visible` outline，不用彩色光晕。
- 动效令牌：`--ease-out: cubic-bezier(.2,.8,.2,1)`；`--dur-fast: 120ms`；`--dur-base: 160ms`；`--dur-slow: 220ms`。
- 层级：`--z-sticky: 50`、`--z-header: 100`、`--z-tabbar: 200`、`--z-actionbar: 210`、`--z-overlay: 500`。

### 3. Element Plus 映射

- `.portal-layout, .auth-page` 作用域：`--el-color-primary` 映射松石青及 light/dark 系列、圆角、文字/边框/填充、字体；`--focus-color: var(--portal-brand)`。
- `.admin-layout` 作用域：`--el-color-primary` 映射 Admin 蓝及 light/dark 系列；`--focus-color: var(--admin-accent)`。
- `:root` 全局映射 Element 状态色到五组语义色（success/warning/danger/info）。

### 4. 全局样式（`frontend/src/styles/global.css`）

- `box-sizing: border-box`；`html/body { margin:0; padding:0; overflow-x: clip; }`；`html { scrollbar-gutter: stable; }`；`#app { min-height: 100vh; }`。
- 字体/底色继承令牌；`button/input/textarea/select { font: inherit; }`；`a { color: inherit; text-decoration: none; }`。
- `:focus-visible { outline: 2px solid var(--focus-color, var(--portal-brand)); outline-offset: 2px; }`。
- `index.html` 的 viewport 必须带 `viewport-fit=cover`。
- 移动端（`max-width: 767px`）Element 触控兜底：`.el-button { min-height:44px }`、`.el-button.is-link { min-width:44px }`、`.el-input .el-input__inner { height:44px }`、`.el-input__wrapper { min-height:44px }`、`.el-input-number` 及增减按钮宽 44px。
- 路由切换（`<Transition name="page" mode="out-in">`）：仅透明度变化，**无位移/缩放/模糊**。
  - `.page-leave-active { transition: opacity 100ms ease-in; }` + `.page-leave-to { opacity: 0 }`；
  - `.page-enter-active { transition: opacity 220ms cubic-bezier(.22,1,.36,1); }` + `.page-enter-from { opacity: 0 }`；
  - `prefers-reduced-motion` 下关闭。

## 🖥️ Part A：Portal 商城

### 1. Portal 布局（`layout/PortalLayout.vue`）

- PC 吸顶顶栏 64px，白底 + 1px 底边：品牌方形松石青 Logo + `ECops 商城`；圆角搜索框（图标 + 输入 + 松石青「搜索」按钮）；右侧 `首页 / 购物车(图标+角标) / 消息(图标+角标) / 用户(首字头像+昵称，链接个人中心) / 运营后台(staff) / 退出`；未登录展示 `登录 / 注册`（注册为描边胶囊）。
- 移动端吸顶头部 56px：Logo + 右侧 3 个 44×44 图标（搜索 / 购物车 / 消息，均带未读/购物车角标，保留全部功能入口）。
- 移动端搜索浮层：Teleport 到 body，顶部面板；返回按钮 44、输入框 16px 字号自动聚焦、清空按钮、搜索按钮 44；Esc/遮罩关闭；锁定 body 滚动；支持「最近搜索」（`localStorage` 键 `ecops_recent_searches`，最多 6 条，可点击重搜/清空）。
- 移动端底部 Tab（固定 56px + `env(safe-area-inset-bottom)`，白底 1px 顶边）：**首页 / 分类 / 订单 / 我的**；42+ 高度图标 + 文字；激活项松石青、图标底浅青胶囊；「分类」点击路由 `/portal?categories=1` 打开首页分类抽屉。
- **沉浸模式**：`/portal/products/:id` 与 `/portal/order/confirm` 移动端隐藏底部 Tab，`.portal-main` 底部 padding 归零；购买/结算栏贴底并适配安全区。
- 页面切换统一使用 `<Transition name="page" mode="out-in">` 包裹 `<router-view>`。

### 2. 账号中心（`components/AccountShell.vue`）

- 用于 Profile、MyOrders、MyCoupons、AddressList、MessagesView。
- PC：两栏 `216px + 1fr`，侧栏 `top:84px` 吸顶；用户摘要卡（松石青浅底首字头像 + 昵称 + 角色）+ 导航卡（个人中心/我的订单/我的优惠券/收货地址/消息中心 + staff 运营后台）。
- 激活项为浅青底 + ink 文字，**激活指示块在菜单项之间平滑滑动 180ms**（参考 Lucian 040/048），不滑动页面内容；链接 hover 仅背景变化。
- 移动端（≤767px）隐藏侧栏，继续使用底部 Tab 与页面入口。
- 套入 AccountShell 的页面移除原来的 `max-width:820px; margin:auto` 居中单列。

### 3. 首页（`views/portal/HomeView.vue`）

- 顶部：分类 chip 条（PC 换行、移动端横滑 + 44px 触控；PC 显示 `productCount` 数量，移动端隐藏数量）；标题（`精选商品` / 分类名 / `搜索「关键词」`）+ `共 N 件商品`；有筛选时显示可关闭的筛选摘要 chip（`搜索：xxx ×`、`分类：xxx ×`、`清除全部`）。
- 商品网格：**≥1200px 5 列 / ≤1199px 4 列 / ≤900px 3 列 / ≤600px 2 列**；gap 16 / 移动 10。
- 商品卡（整卡 `<router-link>`）：
  - 封面：`aspect-ratio: 4/3`，中性渐变 `--color-placeholder-bg → #f7fbfb` + 点阵纹理 + 线性图片图标 + 占位文案胶囊（`coverText` 隐藏 `cover-N`）；hover 时文案轻微 scale 1.03（仅 fine pointer）。
  - 信息层级：标题（15px/600，2 行截断，`min-height:2.8em` 保证对齐）→ 副标题或分类（单行省略）→ 底部：价格与分类胶囊/无报价 badge。
  - 价格：`¥`（12px）+ 整数（20px/700，移动 18px）+ 小数（12px，`.00`）使用 `--portal-brand-ink`；`minPrice === null` 仅显示中性「暂无报价」badge。
  - 卡片 hover 上浮 2px + 边框加深 + `--shadow-md`；focus-visible 主色描边；active 轻微缩放。
- 状态：首次加载 10 张骨架卡（4/3 封面 + 2 行条 + 价格条，shimmer）；底部追加加载 2 张骨架 + 「正在加载更多…」；空状态/错误内联面板带动作按钮；到底显示分隔线「已经到底了」；保留 IntersectionObserver 自动加载与请求时序/竞态取消逻辑，筛选变化不重复请求（如仅开关 `categories` 参数时）。
- 移动端分类抽屉：`?categories=1`，底部弹出，标题 + 44px 关闭，2 列分类选项（名称 + 商品数，高度 ≥48px，选中浅青底）；点击选择分类并关闭。
- 长列表滚动 >600px 显示右下角 44×44「回到顶部」按钮（移动端位于 Tab 上方）。

### 4. 商品详情（`views/portal/ProductDetail.vue`）

- PC：面包屑 `首页 / 分类 / 商品详情`，可跳分类列表；Grid 布局 `1fr 380px`，areas：`gallery panel / info panel`；`≤900px` 右栏 340px；`≤767px` 单列 `gallery / panel / info` + 移动返回按钮替代面包屑。
- 右侧购买面板：sticky `top:84px`、**不做内部滚动**（无 max-height/overflow）；标题 `h1` 22px + 副标题 + 分类/规格数 tag；价格盒浅灰底 + 28px 主色价格；规格选择卡 2 列（`role=radiogroup`/`role=radio`，选中主色描边 + 浅青底 + 右上角圆勾，SKU 名单行省略）；数量自定义步进器（移动端按钮 44px）；PC 加入购物车（描边）/立即购买（实心）按钮 46px；服务与说明 3 条（13px，高对比）。
- 版本差异表（SKU > 1 时）：列为 `版本 + 所有 SKU specAttrs 名称并集 + 价格`；选中行浅青底 + 当前 badge；**所有单元格 `white-space: nowrap`**，表格 `width: max-content; min-width: 100%`，外层 `.diff-table-wrap` 横向滚动；移动端显示提示「左右滑动查看完整对比」且第一列 sticky 固定（背景随行状态）；行点击可切换 SKU。
- 详情信息区：`<details>` 折叠区——「商品详情」默认展开（分段文本）、「规格参数」默认收起（当前 SKU 属性两列表格，移动端单列）；摘要箭头旋转。
- 状态：加载骨架屏；商品不存在空状态 +「返回商城」；`addToCart` / `buyNow` 的登录跳转、redirect、提示、接口调用保持原逻辑。
- 移动端固定购买栏：`position:fixed; bottom:0; z-index:210`，`padding-bottom: calc(8px + env(safe-area-inset-bottom))`；左侧当前价 + 右侧加入购物车/立即购买 44px；页面底部预留 `calc(84px + env(safe-area-inset-bottom))`；底部 Tab 隐藏。

### 5. 购物车（`views/portal/CartView.vue`）

- PC 商品行为 Grid 对齐：`36px 84px minmax(0,1fr) 90px 124px 100px 56px`，表头列：商品信息 / 单价 / 数量 / 小计 / 操作；`.cart-controls { display: contents }` 让单价/数量/小计进入网格列；移动端恢复两行卡片（勾选+封面+信息 / 价格+数量+小计）并隐藏表头。
- 无效商品浅灰底 + 中性失效 tag，不可勾选；原生 checkbox 20px 放在 44px 点击区内；数量按钮 36px（移动 44px）。
- 结算栏：PC fixed 底部居中 max-width 1200 圆角顶部；移动端 `bottom: calc(56px + env(safe-area-inset-bottom))`（位于 Tab 上方），z-index 210；全选/删除选中/已选件数/合计/去结算 44px；页面底部预留 ≥92px。
- 封面占位文案同样隐藏 `cover-N`，回退分类名。

### 6. 确认订单（`views/portal/OrderConfirm.vue`）

- 标题「确认订单」。
- PC：两栏 `1fr 300px`；左侧商品卡（购物车多商品或立即购买单商品）+ 收货信息卡（常用地址选择按钮 + 手动表单）；右侧 sticky `top:84px` 订单汇总卡：商品件数、收货人、合计（大号主色）、提交订单（实心）、放弃订单（描边）、Mock 支付提示；底部固定结算条 **PC 隐藏**。
- 收货表单 PC 两列网格（收货人/手机号并排，收货地址通栏）；移动端单列。
- 移动端：汇总卡隐藏；固定结算条 `bottom:0` + 安全区 padding、z-index 210、Tab 隐藏；页面底部预留 `calc(92px + env(safe-area-inset-bottom))`；输入框/按钮/输入数字控件 ≥44px。
- 地址默认 badge 可用 Element warning tag；保留原有校验、地址预填、放弃订单确认、提交 payload 与跳转逻辑。

### 7. 个人中心（`views/portal/ProfileView.vue`）

- 套入 AccountShell。
- PC：用户信息卡通栏（头像 + 昵称 + 角色 badge + 账号/手机号/邮箱，无渐变/光晕）；下方双列：左「我的订单」4 个快捷入口（SVG 图标：待付款/待发货/已发货/已完成），右「我的服务」（我的优惠券/收货地址管理/我的订单/运营后台 staff）；**PC 隐藏底部退出按钮**（使用右上角退出）。
- 移动端：单列；退出登录保留在底部，改为中性描边 + 红色文字、500 字重，不抢眼；快捷入口触控高度 ≥84px。

### 8. 我的订单 / 优惠券 / 地址 / 消息 / 登录注册

- 均使用 AccountShell + 既有令牌：
  - `MyOrders`：状态筛选 chip（移动 44px）；状态 badge 用语义色类（待支付 warning / 已支付待发货与已发货 info / 已完成 success / 已取消 neutral / 异常 danger）；订单信息 PC 两列网格、移动单列；Mock 支付按钮 44px。
  - `MyCoupons`：PC 2 列、移动 1 列；金额区松石青浅底，卡片中性白；状态用 Element tag（语义色已映射）；meta 13px `--color-text-3`。
  - `AddressList`：PC 两列卡片（内容 + 底部操作区），移动单列；默认 badge 自绘浅青；「返回个人中心」仅移动显示；弹窗 `width="min(480px, 92vw)"`、圆角 16、header/body/footer 分隔与 44px 按钮。
  - `MessagesView`：分类 Tab（带未读计数，移动 44px）；未读白底浅青边框 + 主色圆点；类型 badge 固定语义色；内容 2 行截断；全部已读/加载更多保留。
  - `LoginView / RegisterView`：中性浅底 + 白色卡片（圆角 16，`--shadow-sm`）；松石青主按钮；输入框/按钮/底部链接 44px 高；移除渐变背景与橙色局部色。

## 🛠️ Part B：Admin / Agent 后台

### 1. Admin 布局（`layout/AdminLayout.vue`）

- 浅色克制后台：侧栏固定 208px 白底 + 1px 右边框，顶部 56px Logo（蓝色方形 + ECops 运营后台）；菜单来自 `/api/auth/menus`（menuType=2），项高 40、圆角 8、hover 浅灰、激活 `--admin-accent-soft` 底 + 蓝字，**无单侧色条**。
- `≤1023px` 侧栏折叠为 64px，仅显示菜单首字（`.menu-short`）；内容区 `margin-left` 同步。
- 顶栏 56px sticky 白底 + 底边：面包屑 + 右侧用户名/角色 tag/退出（触控 44 移动）。
- 内容区 `--color-bg-page`、padding 20（移动 12）；通过 `:deep` 统一：`.el-card` 圆角 12 + 边框、`.el-table` 表头 40px/行 44px/紧凑 36px、`.el-tag` 高 22px 圆角 4px、`.el-button`/输入圆角 8px、筛选栏/分页 flex-wrap、`.el-dialog` max-width 94vw + 圆角 16 + 分区 padding。
- 页面切换 `<Transition name="page">` 同全局纯淡入。

### 2. 工作台（`views/admin/Workbench.vue`）

- 顶部标题「运营工作台」+ `统计范围：近 7 日 · 更新于 HH:mm:ss` + 刷新按钮；失败时内联错误条 + 重试；首次加载才显示遮罩，刷新保留旧数据。
- 4 个 KPI 卡（全部从现有 `DashboardStatsVO` 派生，不改接口）：
  1. `近 7 日销售额合计`（`salesTrend` 求和，千分位 `¥13,741.00`，note 按日销售额求和）；
  2. `订单总数`（`orderStatusDistribution` 求和，note 待支付 X · 异常 Y）；
  3. `低库存预警 TOP10`（`lowStockTop10.length`，note 统计接口返回的预警条数）；
  4. `Agent 任务完成率`（`agentTaskCompletionRate`，note 异常处理任务自动完成比例）。
- 主区非对称网格 `minmax(0,2fr) minmax(0,1fr)`（≤900px 单列）：
  - 销售额趋势：折线 + 面积透明度 0.10，主色 Admin 蓝，Y 轴/tooltip 千分位；标题右侧显示 `日均 ¥… · 峰值 ¥…（MM-DD）`；空数据覆盖层。
  - 订单状态分布：圆环（无外置标签）+ 右侧可点击状态列表（色点、状态名 nowrap、`N 单`、占比），点击跳 `/admin/orders?status=N`；标题右侧「订单管理 ›」；空数据覆盖层。
  - 库存预警 TOP10：横向条形图，Y 轴只显示 SKU 编码，条尾显示数值，tooltip 显示完整 SKU 名称与可用库存；标题右侧「库存管理 ›」链接 `/admin/stocks?lowStock=true`；空数据覆盖层。
  - Agent 任务完成率：CSS `conic-gradient` 进度环（≥80 绿 / 60–79 黄 / <60 红）+ 完成率数值 + 统计口径/当前判断/提示；标题右侧「任务列表 ›」。
- 图表统一字体、文字 `#43505A/#5F6D77`、网格 `#E4E9EB`、轴线 `#CBD5D8`；状态色映射与全站一致；保留 resize 与 dispose。

### 3. 其它后台页面

- 统一令牌配色（替换 `#303133/#606266/#909399/#f5f7fa/#ebeef5/#f56c6c/#67c23a/#409eff`）；状态映射对齐：处理中/执行中/RUNNING 使用蓝色（`primary`），待处理 `warning`，成功 `success`，失败/异常 `danger`，取消/已取消 `info/neutral`。
- 所有弹窗宽度改为 `min(px, 92vw)` 或 `min(px, 94vw)`。
- `OrderList` 读取 `route.query.status` 初始化状态筛选；`StockList` 读取 `route.query.lowStock` 初始化低库存筛选（供工作台下钻）。
- **表格禁止非必要换行**：短字段列宽留足并单行；如 `UserList` 角色列宽 170px，使用 `.role-cell` inline-flex 单行（tag + 角色名 nowrap + title），同时调整列宽（ID 60 / 用户名 100 / 昵称 100 / 手机 120 / 邮箱 min 140 / 角色 170 / 状态 80 / 创建时间 168）确保 1280px 下不裁切；长文本用省略 + tooltip，不强行挤成多行。
- `TaskList` 等保留原有筛选、T5 诊断、只读标签与跳转逻辑；`MessageManage`、`Catalog` 等保持原表单/表格结构，仅做令牌、状态标签、宽度和对比度统一。

### 4. Agent 页面

- `TaskTimeline.vue`：顶部工具栏卡（自定义 segmented「实时/回放」+ 任务 ID 输入 + 连接/断开 + 连接状态语义 badge，flex-wrap）；事件改为自定义步骤时间线：左轨状态点（info/success/warning/danger）+ 卡片头部 Agent 名 + 状态 badge + `ProductOpsAgent` 只读建议标签 + 右侧时间/距上一步耗时；内容 `pre-wrap`；JSON/工具调用用 `<details>` 折叠（标题「工具调用 / JSON 数据」，`overflow-x:auto` 的 `pre`）；终态用整卡语义边框/底色（**禁止单侧色条**）；空状态面板；SSE/重试/路由同步逻辑不改。
- `ReplayControl.vue`：工具条（重置/单步/播放主按钮 + 进度条 `role=progressbar` + `进度 x / y`）；事件列表为自定义步骤卡（状态 badge、#ID、时间、摘要、可折叠 payload）；空状态区分未输入任务 ID / 无可回放事件 / 待播放；播放/暂停/单步/重置/防抖加载逻辑不改。
- `ApprovalCenter.vue`：状态映射 PENDING warning、APPROVED success、REJECTED danger、EXECUTING primary、SUCCESS success、FAILED danger；详情弹窗顶部摘要头（动作类型 + 订单号 + 状态 tag）+ 描述列表；底部操作区「关闭 / 拒绝（描边危险） / 通过（主色）」，移动端按钮 44px 并排铺满；原审批确认与状态冲突处理不改。

## ✨ 动效与交互口径

### 允许

- 路由切换：纯透明度双向过渡（100ms 淡出 + 220ms 淡入），**禁止位移/缩放/模糊**。
- 卡片 hover（仅 `(hover:hover) and (pointer:fine)`）：上浮 2px + 边框加深 + `--shadow-md`；封面文案 scale 1.03。
- 按钮 hover 变深、active `scale(.985)`；输入 focus 主色边框 + 3px 软环；链接下划线展开。
- AccountShell 侧栏激活指示块滑动 180ms；Tab/分类栏激活背景过渡 160ms。
- 搜索浮层/分类抽屉 160ms 展开；骨架屏 shimmer；进度条 width 过渡。
- `prefers-reduced-motion: reduce`：关闭以上过渡/动画/位移。

### 禁止

- 整页上下/左右位移淡入、缩放淡入、模糊淡入、逐行 stagger 入场、滚动视差、自动轮播、装饰性循环动效。
- 参考 `docs/frontend-skills/` 时只采用低干扰模式（如 Lucian 040/048 的指示器滑动、079 的骨架屏）；不采用营销页的大幅动效/玻璃/磁吸/彩带/庆祝。`docs/frontend-skills/` 已被 `.gitignore` 忽略，不纳入版本管理。

## 📱 响应式与验收

1. **375px / 414px 为硬验收宽度**，每个 Portal 路由满足：
   - `documentElement.scrollWidth <= innerWidth`，无页面级横向滚动；
   - 可交互按钮/链接/输入触控尺寸 ≥44px（含 Element 控件与 `.el-button.is-link`）；
   - 长标题/副标题/商品名/地址/消息省略或换行不撑破容器；
   - 固定底栏关系：详情/确认订单隐藏 Tab，购买/结算栏 `bottom:0` + safe-area + 底部留白足够；购物车在 Tab 上方（bottom 56px+safe）；内容不被遮挡；
   - 版本差异表单元格不换行，卡片内横滑，首列吸顶。
2. **Admin/Agent 以 PC 为主**：1280px 无页面横向溢出、无表格/弹窗裁切或非预期换行；≤1023px 侧栏折叠；375px 保证无页面级横向滚动，不强行逐项移动适配。
3. **构建与越界检查**：`cd frontend && npm run build` 通过；无后端/API/DB/Flyway/package.json 改动；无新增依赖；无删除功能或业务行为变化。

## 🧪 验收

1. `cd frontend && npm run build` 成功（仅有原有大 chunk 提示）。
2. 375×812、414×896 下 Portal 全部路由（首页、商品详情、购物车、确认订单、订单、优惠券、消息、个人中心、地址、登录、注册）无横向滚动、无 <44px 触控、无底栏遮挡。
3. 新页面沿用 `tokens.css` 变量，无新增散落橙色/默认 Element 蓝；Portal 主色松石青 `#0B7C86`，Admin 主色蓝 `#1D4ED8`。
4. 1280×900 下首页 5 列、工作台非对称图表、个人中心 AccountShell 侧栏滑动指示、确认订单右汇总卡、用户权限表角色单行显示与创建时间完整显示正常。
5. 路由切换仅透明度渐变（100ms 淡出 + 220ms 淡入），无位移/缩放；开启减少动效时无过渡动画。
6. 工作台订单状态列表点击可带 `status` 跳转订单管理、库存链接带 `lowStock=true` 初始化筛选；所有业务接口与原有交互行为保持不变。
