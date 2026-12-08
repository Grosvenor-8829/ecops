# 模块 01：切片1 - 地基与骨架

## 🎯 本切片 Task List（按顺序逐项执行）

- [ ] Task 1: 初始化 Git 仓库，生成 `.gitignore`（忽略 node_modules, target, .idea 等）。
- [ ] Task 2: [后端] 初始化 Spring Boot 3 (3.2.x) 项目结构及 Maven 依赖（Java 21）。
- [ ] Task 3: [后端] 编写 Flyway `V1__init_schema.sql`（建 RBAC 与 agent_def 表）。
- [ ] Task 4: [后端] 编写统一返回体 `Result<T>` 及全局异常拦截。完成 `PaymentProvider` 骨架。
- [ ] Task 5: [前端] 初始化 Vue3+Vite+Pinia+Element Plus 基础框架及响应式布局。
  > 注：Task 2-4 对应下方 Part A 的具体子项，Task 5 对应 Part B 的具体子项；执行时以 Task List 顺序为准，Part A/B 仅提供细节说明。

## ⚠️ 执行与交互规则（必须遵守）

1. **单步推进**：每次回答只推进**一个 Task**。完成当前 Task 后，在回答末尾输出：“✅ 已完成 Task X：[简述]”，并**停下等待人类确认**，不要一次性输出后续任务的代码。
2. **先后端，后前端**：必须先完整执行 Part A（后端任务）并通过验收，然后再执行 Part B（前端任务）。严禁在一次回答中同时输出前后端代码。
3. **越界自检**：在开始每个 Task 的代码编写前，先输出一句话自检（“未引入硬禁止项，未越界”），再开始该 Task 的具体实现。
4. **范围锁定**：每个 Task 只允许修改该 Task 明确列出的文件或配置，不得新增未指定的文件或依赖；若需新增，必须停止并等待人类确认。

---

## 🛠️ Part A：后端任务

### 1. 基础配置

- 根包 `com.ecops`，单模块 Maven。
- 引入依赖：Spring Web, MyBatis-Plus (3.5.x), MySQL, Flyway, Sa-Token, SpringDoc, Redis。

### 2. 代码生成（明确产出物路径）

- 在 `backend/src/main/java/com/ecops/common/result/Result.java` 生成统一返回体。
- 在 `backend/src/main/java/com/ecops/common/exception/GlobalExceptionHandler.java` 生成全局异常拦截。
- 在 `backend/src/main/java/com/ecops/infrastructure/payment/` 下生成 `PaymentProvider` 接口，以及 Mock 和 Alipay 的空实现（用 `@ConditionalOnProperty` 切换）。

### 3. 数据库迁移

- 编写 `backend/src/main/resources/db/migration/V1__init_schema.sql`，创建 `sys_user`, `sys_role`, `sys_menu`, `agent_def` 表。

### 4. 验收命令（预期结果明确）

- `cd backend && mvn clean compile`：预期退出码为 0，无编译报错。
- `mvn spring-boot:run`：预期应用正常启动，检查数据库是否生成了上述 4 张表（sys_user, sys_role, sys_menu, agent_def）。若启动失败或表未生成，请输出错误日志并尝试修复一次；若仍失败，停止并等待人类确认。
- 新建一个测试 Controller 暴露 `GET /api/common/health`，用命令 `curl -s -w "%{http_code}" http://localhost:8080/api/common/health` 测试：
  - **预期**：返回 HTTP 200，且响应体为 `{"code": 0, "message": "success", "data": "ok"}`。若失败，请输出错误日志并尝试修复一次；若仍失败，停止并等待人类确认，不要自行扩大修改范围。

---

## 🎨 Part B：前端任务

### 1. 基础配置

- 请先输出创建项目的 Vite 脚手架命令。
- 在 `frontend/package.json` 中列出需要安装的依赖（Vue3, Pinia, Vue Router, Element Plus (2.x), Axios）。
- 请一次只输出一个配置文件，例如先输出 `vite.config.ts`，再输出 `src/main.ts` 和 `src/App.vue`。

### 2. 页面布局（明确产出物与尺寸要求）

- 建立 `frontend/src/layout/PortalLayout.vue`：**响应式布局**，手机端菜单折叠，使用 Element Plus 的 `el-menu` 与媒体查询断点控制（如 `<768px` 时隐藏侧边栏）。
- 建立 `frontend/src/layout/AdminLayout.vue`：**PC宽屏布局**，固定侧边栏（宽度固定为 `200px`），顶部为导航面包屑。

### 3. 验收命令

- `cd frontend && npm install && npm run dev`：预期启动成功，浏览器访问能看到两个不同布局的入口（如通过路由 `/portal` 和 `/admin` 分别访问）。若失败，请输出终端报错并修复。
