# 模块 08：切片8 - 最小登录权限与前台购物闭环

## 🎯 本切片 Task List（按顺序逐项执行）

- [ ] Task 1: [后端] 登录/注册/当前用户/菜单接口；Sa-Token 拦截器与白名单；共用 `sys_user`，角色 ADMIN/OPERATOR/USER；最小用户/角色/菜单只读接口。
- [ ] Task 2: [后端] 前台商品列表/详情、分类、搜索、SKU 规格属性返回、地址簿 CRUD、个人中心相关接口。
- [ ] Task 3: [后端] 购物车接口与多商品确认订单、Mock 支付、我的订单（状态筛选）、我的优惠券。
- [ ] Task 4: [后端] 消息中心接口：分页列表、分类筛选、未读数、单条已读、全部已读。
- [ ] Task 5: [后端] 后台“模拟库存扣减失败”演示开关，触发 E1。
- [ ] Task 6: [前端] 登录/注册、路由守卫、401 处理、角色菜单；最终导航与移动端适配。
- [ ] Task 7: [前端] 商城首页分类条、搜索、触底无限加载；商品详情增强（左右分区、右栏独立滚动、规格属性卡与参数表、移除版本对比和 SKU 编码、加入购物车/立即购买）。
- [ ] Task 8: [前端] 购物车页、多商品确认订单、个人中心、地址管理、订单筛选、优惠券、消息中心、后台用户角色最小管理。

## ⚠️ 执行与交互规则

1. 单步推进；开始前自检“未引入硬禁止项，未越界”。
2. 共用 `sys_user`，不新建普通用户表；Sa-Token 使用默认 header `satoken`。
3. 白名单至少包含：`/api/auth/login`、`/api/auth/register`、`/api/common/health`、`/api/callback/alipay/notify`、`/api/portal/categories`、`/api/portal/products`、`/api/portal/products/**`。
4. 只允许引入 `spring-security-crypto` 做 BCrypt 密码哈希；不引入完整 Spring Security。
5. 不接真实支付/物流/短信；不新建独立手机版。地址簿使用 `user_address` 表，订单同时保存收货快照，历史订单不受地址簿修改影响。
6. 购物车、下单、我的订单、地址、消息、优惠券接口均需登录，userId 一律取自 Sa-Token 并校验归属本人。

## 🛠️ Part A：后端任务

### 1. 认证与 RBAC

- 角色：ADMIN、OPERATOR、USER；初始化 admin/operator/user 演示账号（密码 BCrypt，演示用 123456）。
- `POST /api/auth/login`、`POST /api/auth/register`、`GET /api/auth/me`、`GET /api/auth/menus`。
- 密码 BCrypt 存储；Sa-Token 登录 token；拦截器读取默认 `satoken`；未登录 401，无权限 403。
- `sys_menu`、`sys_role_menu` 配置菜单；前端按角色显示菜单。
- 最小用户/角色/菜单管理接口：`GET /api/admin/users`、`GET /api/admin/roles`、`GET /api/admin/menus`；不做数据权限/字段权限。
- 管理员与运营人员共享业务模块权限，差异在系统管理边界：ADMIN 可访问用户/角色/菜单管理，OPERATOR 不可；两者均可访问后台消息管理。

### 2. 前台商品、分类、搜索与地址簿

- `GET /api/portal/categories`：游客可访问；只返回启用分类（可附带商品数）。
- `GET /api/portal/products?pageNum&pageSize&categoryId&keyword`：游客可访问；只返回上架 SPU。
- `GET /api/portal/products/{spuId}`：SPU 完整信息 + 上架 SKU（含 `specAttrs`、价格）；后端只返回上架 SKU，不返回 SKU 状态/库存可售字段；移除版本对比和 SKU 编码展示，但接口可保留字段。
- 地址簿：
  - `GET /api/portal/addresses`
  - `POST /api/portal/addresses`
  - `PUT /api/portal/addresses/{id}`
  - `DELETE /api/portal/addresses/{id}`
  - `PUT /api/portal/addresses/{id}/default`
  - 归属隔离；下单页可选择地址预填 `receiverName/receiverPhone/receiverAddress`。
  - 地址簿规则：每用户最多 20 条；首个地址自动设为默认；设默认时事务内清除该用户其它默认地址；删除默认地址后自动将最近更新的地址补位为默认；收货人 ≤50、手机号严格匹配 `^1[3-9]\d{9}$`、地址 ≤255；所有操作仅限本人地址。

### 3. 购物车、下单与支付

- 购物车：
  - `GET /api/portal/cart`：当前用户购物车列表（关联 SPU/SKU/分类，返回上架状态、规格、当前单价、数量、小计、封面占位）。
  - `POST /api/portal/cart/items`：`{skuId, quantity}`；校验 SKU 上架且 SPU 上架；同 SKU 有效记录累加数量，单条上限 99。
  - `PUT /api/portal/cart/items/{id}`：修改数量（1~99），校验归属。
  - `DELETE /api/portal/cart/items/{id}`：删除单条，校验归属。
  - `DELETE /api/portal/cart/items?ids=...`：批量删除勾选条目，校验归属。
- 下单：`POST /api/portal/orders`
  - 立即购买单商品：`{skuId, quantity, receiverName, receiverPhone, receiverAddress}`（兼容旧 `addressId` 忽略）。
  - 购物车结算多商品：`{items:[{skuId,quantity}], cartItemIds:[...], receiverName, receiverPhone, receiverAddress}`。
  - 用户 ID 从 Sa-Token 获取；未登录返回 401；不信任前端价格。
  - `items` 中重复 `skuId` 合并数量后按 `skuId` 升序校验并逐项预占库存；任一失败整体回滚；`cartItemIds` 必须全部属于当前用户且未删除，否则整单失败；成功后软删对应 `cartItemIds`；订单写 `order` + 多条 `order_item`。
- Mock 支付：`POST /api/portal/orders/{id}/pay`；默认支付成功并扣减库存；支付失败/超时释放。
- `GET /api/portal/orders/my?pageNum&pageSize&status`：我的订单，支持状态筛选。
- `GET /api/portal/coupons/my`：我的优惠券。

### 4. 消息中心

- `GET /api/portal/messages?category=&pageNum=&pageSize=`：当前用户消息分页，支持全部/ORDER/COUPON/SYSTEM 筛选，时间倒序。
- `GET /api/portal/messages/unread-count`：返回未读总数与各分类未读数。
- `PUT /api/portal/messages/{id}/read`：标记单条已读（校验归属，幂等）。
- `PUT /api/portal/messages/read-all`：当前用户全部未读标记已读。

### 5. E1 演示开关

- `POST /api/admin/orders/{id}/simulate-deduct-fail`：仅 ADMIN/OPERATOR；模拟支付成功但库存扣减失败，写 `order_anomaly` E1，写 `operation_log` 标记 MANUAL_DEMO，写异常消息；不自动发起 Agent 任务，由后台异常详情手动发起。
- 保留预置 E1~E5 强异常。

## 🎨 Part B：前端任务

### 1. 登录、守卫与菜单

- 登录/注册页；Pinia 保存 token；Axios 拦截器加 `satoken` header；401 清 token 跳登录，403 提示无权限。
- 路由守卫 + meta.roles；后台菜单按角色显示；普通用户登录后进入 Portal。
- 后台：用户/角色/菜单最小列表；订单详情加“模拟扣减失败”按钮（仅 ADMIN/OPERATOR）。

### 2. 最终导航与移动端

- PC 顶部：Logo、搜索框、**首页 / 购物车 / 消息 / 个人中心（昵称）/ 运营后台（仅 ADMIN/OPERATOR）/ 退出**；移除顶部“我的订单 / 我的优惠券”独立入口。
- 移动端顶部：Logo + 全宽搜索框（可正常输入并提交搜索，修复搜索图标点击无反应）；底部固定 Tab：**首页 / 购物车 / 消息 / 我的**；移除“订单 / 优惠券 / 分类”底部 Tab。
- 分类条位于首页内容区顶部；购物车数量角标与消息未读角标登录后展示。
- `/portal/orders`、`/portal/coupons` 保留路由，仅通过个人中心和消息跳转进入。
- 全局样式口径：`html/body` 重置 `margin/padding=0`；`overflow-x: clip`（不使用 `overflow-x: hidden` 包裹 `position: sticky` 祖先）；`html { scrollbar-gutter: stable; }` 保证长短页面切换时导航不左右抖动。

### 3. 首页、搜索与无限加载

- 首页增加分类导航（PC 顶部换行分类标签，移动端横向滑动分类标签）。
- 搜索：PC 顶部搜索框回车/点击跳转 `/portal?keyword=...`（后端商品接口为 `GET /api/portal/products?keyword=...`）；移动端全宽搜索框，提交后跳转并筛选。
- 分页改为触底无限加载/“加载更多”：维护累积列表，筛选/搜索变化重置；加载中 loading，失败可重试；没有更多显示“已加载全部商品”，不再使用数字页码。
- 卡片信息层级：封面占位、标题、副标题/分类、价格、分类。

### 4. 商品详情增强

- PC：左右分区，左侧主图占位，右侧信息栏在视口内独立滚动；移动端上图下信息。
- 展示：标题、副标题、分类、价格、规格选择卡（`specName`）、数量选择、服务说明；前端不展示 SKU 缺货/下架状态（后端仅返回上架 SKU）。
- 商品详情为单页卡片：亮点卡 + 参数网格 + 商品介绍（渲染 `spu.description` 分段文本），无 Tab/折叠区；移除版本对比和 SKU 编码展示。
- 规格属性亮点卡取 `sku.specAttrs` 前 4 项，参数表展示当前规格全部属性（种子每规格 5 项、最多 10 项）；切换规格时价格、亮点卡、参数表实时联动。
- 操作按钮：PC 在右侧下单面板中提供 **加入购物车 + 立即购买**；移动端为底部固定操作栏提供同样两个按钮。
- 加入购物车成功更新角标并提示；立即购买走单商品下单/确认订单路径；未登录先跳登录并保留回跳地址。

### 5. 购物车与多商品确认订单

- 新增 `/portal/cart` 购物车页（requiresAuth）：
  - PC 宽屏 + 移动端 H5；商品列表（封面、名称、规格、单价、数量步进器）、单条删除、批量删除、全选/单选、已选数量与合计、去结算。
  - 下架/失效商品置灰不可勾选与结算并提示；空购物车引导去逛逛。
- 改造 `OrderConfirm.vue`：
  - 支持 `from=cart&cartItemIds=...`：加载选中购物车商品，展示多商品明细与合计，沿用地址簿选择/预填，提交多 `items + cartItemIds`。
  - 保留立即购买 `spuId/skuId/quantity` 模式；提交成功后跳转“我的订单”。
  - 确认订单页“放弃订单”：点击弹出二次确认（“放弃订单”/“继续结算”）；确认后购物车来源返回 `/portal/cart`，立即购买来源返回对应商品详情页；不生成订单、不扣库存、不删除购物车。

### 6. 个人中心、订单、优惠券、消息

- 个人中心 `/portal/profile`：用户信息卡、订单状态快捷入口（待付款/待发货/已发货/已完成 4 个）、我的优惠券、地址管理、退出登录；已取消/异常状态在“我的订单”状态筛选中查看。
- 地址管理 `/portal/addresses`：列表、新增、编辑、删除、设默认；下单页可预填。
- 我的订单 `/portal/orders`：支持 `status` 筛选；展示收货信息快照。
- 我的优惠券 `/portal/coupons`。
- 消息中心 `/portal/messages`（requiresAuth）：顶部分类 Tab（全部/订单/优惠券/系统）+ 未读数/红点；消息卡片（标题、内容、时间、未读标记），点击标记已读并按 `targetPath` 跳转；全部已读；空状态；移动端适配。
- 后台手动发送的消息（`user_message.biz_type=MANUAL`）会同时出现在用户消息中心与后台消息发送记录中，后台发送记录可查看接收用户与已读状态（见 06 消息管理）。

## 🧪 验收

1. admin/operator/user 可登录；未登录访问后台返回 401；普通用户访问后台菜单被拒；白名单接口游客可访问。
2. 前台商品列表只显示上架 SPU；分类、关键字搜索、触底加载/到底提示正常；商品详情展示规格属性与参数表，移动端无溢出。
3. 商品详情“加入购物车”/“立即购买”；购物车增删改、多选、合计；多商品下单生成一笔订单多条明细且库存预占/支付扣减正确；库存不足整体回滚。
4. 地址簿 CRUD/默认地址/归属隔离正常；下单页预填；历史订单收货快照不受地址簿修改影响。
5. Mock 支付成功后 DEDUCT 流水正确；模拟扣减失败后 `order_anomaly` 出现 E1 并写消息。
6. 后台异常详情可发起 Agent 任务；审批通过发券后“我的优惠券”可见并写 COUPON 消息。
7. 消息中心列表/筛选/未读/单条已读/全部已读/归属隔离正确；导航角标正确；PC 顶部与移动端底部 Tab 符合最终口径。
8. `cd backend && mvn clean compile`、`cd frontend && npm run build` 通过；375px/414px 无水平滚动条，关键购买/结算按钮高度 ≥40px。
