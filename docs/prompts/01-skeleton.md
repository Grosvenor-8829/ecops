# 模块 01：切片1 - 地基与骨架

## 🎯 本切片 Task List（按顺序逐项执行）

- [ ] Task 1: 初始化 Git 仓库，生成 `.gitignore`（忽略 node_modules, target, .idea 等）。
- [ ] Task 2: [后端] 初始化 Spring Boot 3 (3.2.x) 项目结构及 Maven 依赖（Java 21）。
- [ ] Task 3: [后端] 编写 Flyway `V1__init_schema.sql`（建 RBAC 与 agent_def 表，最终含 `sys_role_menu`）。
- [ ] Task 4: [后端] 编写统一返回体 `Result<T>` 及全局异常拦截。完成 `PaymentProvider` 骨架。
- [ ] Task 5: [前端] 初始化 Vue3+Vite+Pinia+Element Plus 基础框架及响应式布局。

## ⚠️ 执行与交互规则

1. 单步推进，每次只推进一个 Task，完成后停下等待确认。
2. 先 Part A 后端，再 Part B 前端，不得一次同时输出前后端代码。
3. 编写前输出“未引入硬禁止项，未越界”。
4. 范围锁定，新增文件或依赖必须停下确认。

## 🛠️ Part A：后端任务

### 1. 基础配置

- 根包 `com.ecops`，单模块 Maven。
- 依赖：Spring Web, MyBatis-Plus (3.5.x), MySQL, Flyway, Sa-Token, SpringDoc, Redis；密码哈希仅允许 `spring-security-crypto`（BCrypt），不引入完整 Spring Security。

### 2. 代码生成

- `backend/src/main/java/com/ecops/common/result/Result.java`
- `backend/src/main/java/com/ecops/common/exception/GlobalExceptionHandler.java`
- `backend/src/main/java/com/ecops/infrastructure/payment/` 下 `PaymentProvider`、Mock、Alipay 空实现，`@ConditionalOnProperty` 切换。

### 3. 数据库迁移

- `backend/src/main/resources/db/migration/V1__init_schema.sql`，创建 `sys_user`、`sys_role`、`sys_menu`、`sys_role_menu`、`agent_def`。

### 4. 验收命令

- `cd backend && mvn clean compile`：退出码 0。
- `mvn spring-boot:run`：启动成功，数据库生成上述表。
- `curl -s -w "%{http_code}" http://localhost:8080/api/common/health`：HTTP 200，响应 `{"code":0,"message":"success","data":"ok"}`。

## 🎨 Part B：前端任务

### 1. 基础配置

- 输出 Vite 创建命令；`package.json` 包含 Vue3、Pinia、Vue Router、Element Plus 2.x、Axios。
- 一次只输出一个配置文件：`vite.config.ts`、`src/main.ts`、`src/App.vue`。

### 2. 页面布局（最终口径）

- `src/layout/PortalLayout.vue`：C 端布局，禁止使用后台垂直 `el-menu` 侧边栏。
  - PC 顶部：Logo、搜索框、**首页 / 购物车 / 消息 / 个人中心（昵称）/ 运营后台（仅 ADMIN/OPERATOR）/ 退出**；移除顶部“我的订单 / 我的优惠券”独立入口。
  - 移动端：顶部 Logo + 全宽搜索框（可正常输入并提交搜索），底部固定 Tab：**首页 / 购物车 / 消息 / 我的**；不再设置“订单 / 优惠券 / 分类”底部 Tab。
  - 分类条位于首页内容区顶部，不单独占底部 Tab；订单与优惠券页面保留路由，从个人中心和消息进入。
  - 登录后展示购物车数量角标与消息未读角标；未登录不请求或展示 0。
  - 全局样式口径：`html/body` 重置 `margin/padding=0`；`overflow-x: clip`（不使用 `overflow-x: hidden` 包裹 `position: sticky` 祖先）；`html { scrollbar-gutter: stable; }` 保证长短页面切换时导航不左右抖动。
- `src/layout/AdminLayout.vue`：PC 宽屏后台布局，固定侧边栏宽度 `200px`，顶部面包屑。

### 3. 验收命令

- `cd frontend && npm install && npm run dev`：启动成功；访问 `/portal` 看到顶部导航；缩窄窗口看到底部 Tab（首页/购物车/消息/我的）；访问 `/admin` 看到侧边栏。
