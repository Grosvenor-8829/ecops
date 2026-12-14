# 模块 08：切片8 - 最小登录权限与前台购物闭环

## 🎯 本切片 Task List

- [ ] Task 1: [后端] 登录/注册/当前用户/菜单接口；Sa-Token 拦截器与白名单；共用 `sys_user`，角色 ADMIN/OPERATOR/USER。
- [ ] Task 2: [后端] 前台商品列表/详情、下单、Mock 支付、我的订单、我的优惠券。
- [ ] Task 3: [后端] 后台“模拟库存扣减失败”演示开关，触发 E1。
- [ ] Task 4: [前端] 登录/注册、路由守卫、401 处理、角色菜单；前台商品/下单/我的订单/我的优惠券；后台用户角色最小管理。

## ⚠️ 执行与交互规则

1. 单步推进；开始前自检“未引入硬禁止项，未越界”。
2. 共用 `sys_user`，不新建普通用户表；Sa-Token 使用默认 header `satoken`。
3. 白名单至少包含：`/api/auth/login`、`/api/auth/register`、`/api/common/health`、`/api/callback/alipay/notify`、允许游客访问的前台商品接口。
4. 只允许引入 `spring-security-crypto` 做 BCrypt 密码哈希；不引入完整 Spring Security；新增依赖前停下确认。
5. 不接真实支付/物流/短信；不新建地址表，地址冗余到订单。

## 🛠️ Part A：后端任务

### 1. 认证与 RBAC

- 角色：ADMIN、OPERATOR、USER；初始化 admin/operator/user 演示账号。
- `POST /api/auth/login`、`POST /api/auth/register`、`GET /api/auth/me`、`GET /api/auth/menus`。
- 密码 BCrypt 存储；Sa-Token 登录 token；拦截器读取默认 `satoken`；未登录 401，无权限 403。
- `sys_menu`、`sys_role_menu` 配置菜单；前端按角色显示菜单。
- 最小用户/角色/菜单管理接口：`GET /api/admin/users`、`GET /api/admin/roles`、`GET /api/admin/menus`；不做数据权限/字段权限。

### 2. 前台商品与下单

- `GET /api/portal/products?pageNum&pageSize&categoryId&keyword`：只返回上架 SPU。
- `GET /api/portal/products/{spuId}`：SPU + 上架 SKU。
- 下单：`POST /api/portal/orders` 请求 `{skuId, quantity, receiverName, receiverPhone, receiverAddress}`；兼容旧 `addressId` 可忽略。
- 用户 ID 从 Sa-Token 获取；未登录正式返回 401，开发 profile 可 mock。
- Mock 支付：`POST /api/portal/orders/{id}/pay`；默认支付成功并扣减库存；支付失败/超时释放。
- `GET /api/portal/orders/my?pageNum&pageSize`；`GET /api/portal/coupons/my`。

### 3. E1 演示开关

- `POST /api/admin/orders/{id}/simulate-deduct-fail`：仅 ADMIN/OPERATOR；模拟支付成功但库存扣减失败，写 `order_anomaly` E1，写 `operation_log` 标记 MANUAL_DEMO；不自动发起 Agent 任务，由后台异常详情手动发起。
- 保留预置 E1~E5 强异常。

## 🎨 Part B：前端任务

- 登录/注册页；Pinia 保存 token；Axios 拦截器加 `satoken` header；401 清 token 跳登录，403 提示无权限。
- 路由守卫 + meta.roles；后台菜单按角色显示；普通用户登录后进入 Portal。
- 前台：商品列表/详情、下单页（地址表单）、Mock 支付、我的订单、我的优惠券。
- 后台：用户/角色/菜单最小列表；订单详情加“模拟扣减失败”按钮（仅 ADMIN/OPERATOR）。

## 🧪 验收

1. admin/operator/user 可登录；未登录访问后台返回 401；普通用户访问后台菜单被拒。
2. 前台商品列表只显示上架 SPU；下单后 `order`、`order_item`、`stock_flow` LOCK 正确。
3. Mock 支付成功后 DEDUCT 流水正确；模拟扣减失败后 `order_anomaly` 出现 E1。
4. 后台异常详情可发起 Agent 任务；审批通过发券后“我的优惠券”可见。
5. `cd backend && mvn clean compile`、`cd frontend && npm run build` 通过。
