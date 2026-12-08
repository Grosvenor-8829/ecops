# 模块 05：切片5 - 实验导出与报表收尾

## 🎯 本切片 Task List（按顺序逐项执行）

- [ ] Task 1: [后端] 编写 Flyway V5 迁移脚本，创建 `experiment_run` 表，并实现 CSV 导出 API。
- [ ] Task 2: [工程化] 编写 `docker-compose.yml`（包含 mysql、redis、backend、frontend 四个服务）与 GitHub Actions 的 CI 流程。
- [ ] Task 3: [前端] 开发后台工作台 `Workbench.vue`，引入 4 个 ECharts 图表。
- [ ] Task 4: [前端] 进行全站 H5 响应式微调与溢出修复。

## ⚠️ 执行与交互规则（必须遵守）

1. **单步推进**：每次回答只推进**一个 Task**。开始前输出“▶ 开始 Task X”；完成后输出“✅ 已完成 Task X”及自检结果（逐条对照本 Task 对应的硬性断言标准），等待人类回复“确认继续”后再推进下一个 Task。不得在一个回答中同时推进多个 Task，不得跳过 Task 顺序。
2. **越界自检与阻断**：开始编写代码前输出“未引入硬禁止项，未越界”。若发现当前 Task 需要修改本切片 Task List 范围之外的文件或功能，停止并说明越界点，等待人类确认。
3. **验收断言**：以本提示词底部给出的“硬性断言标准”为准，未通过不得标记完成。

---

## 🛠️ Part A：后端与工程化任务

### 1. 实验数据导出 (Task 1)

- Flyway V5: 创建 `experiment_run` 表，迁移脚本文件置于项目既有 Flyway 迁移目录下，命名遵循现有 V1–V4 的命名规范。前置假设：当前 Flyway 版本已到 V4，V5 为紧接着的下一个版本。
- `ExportService`: 提供 `GET /api/agent/experiments/{batch}/export` 接口，`{batch}` 为路径变量，代表实验批次号。
- **CSV 格式硬性要求**：
  - 响应内容类型 `text/csv`；`Content-Disposition` 文件名 `experiment_{batch}.csv`（`{batch}` 替换为实际批次号）。
  - 表头固定为：`task_id,task_name,duration_ms,token_cost,status,created_at`（顺序不可变，字段缺失用空字符串占位，不得增删列）。
  - 错误处理：如果批次号不存在返回 HTTP 404，无权限返回 403；错误响应体不得为 CSV 格式。

### 2. 工程化部署与 CI (Task 2)

- **Docker Compose 编写**：
  - 必须包含 4 个服务：`mysql:8.0`、`redis:7`、`backend`、`frontend`，服务名与镜像标签不得更改。
  - 前置假设：Java 版本 21，Node 版本 18+。
  - 必须配置自定义网络 `ecops-network` 确保服务互通；为 `mysql` 配置健康检查（`healthcheck`），并让 `backend` 通过 `depends_on` 的 `condition: service_healthy` 确保 mysql 健康后再启动。
- **GitHub Actions 编写**：
  - 在 `.github/workflows/ci.yml` 中定义。
  - 触发条件：推送到 `main` 分支或向 `main` 发起 PR。
  - 步骤严格按序：Checkout -> 配置 Java 21 -> 运行 `cd backend && mvn clean compile` -> 配置 Node 18 -> 运行 `cd frontend && npm install && npm run build`；任一步骤失败即整体失败。

---

## 🎨 Part B：前端任务

### 1. 后台工作台图表 (Task 3)

- 产出物：`src/views/admin/Workbench.vue`。
- 使用 ECharts 展示 4 个固定图表：
  - 销售额趋势（折线图）
  - 订单状态分布（饼图）
  - 库存预警 TOP10（柱状图）
  - Agent 任务完成率（仪表盘）
- **数据来源**：若后端未提供对应的统计 API，允许在组件内使用 `mock` 数据进行占位，但**必须在每个 mock 数据处编写注释说明** `// TODO: 替换为真实 API`。
- **尺寸要求**：所有图表必须在容器宽度缩小到 `375px` 时不产生横向溢出；每个图表实例均需注册 `resize` 监听，在容器尺寸变化时调用 `chart.resize()`。

### 2. 响应式全站微调 (Task 4)

- 检查页面：前台的 `OrderConfirm.vue`、`MyOrders.vue` 等核心页面。
- **视口要求**：使用浏览器开发者工具，切换至 iPhone SE (`375px`) 和 iPhone XR (`414px`) 两种视口逐一验证。
- **修复目标**：
  - 确保页面没有水平方向的滚动条（`overflow-x: hidden`）。
  - 文字不得被截断（对可能溢出的文本使用 `text-overflow: ellipsis` 处理）。
  - 按钮可点击区域不得小于 `44px * 44px`。

---

## 🧪 验收命令（硬性断言标准）

**硬断言（必须通过）**

1. **后端导出**：使用 curl 访问 `GET /api/agent/experiments/{batch}/export`，预期返回状态 200，且响应体的第一行为 `task_id,task_name,duration_ms,token_cost,status,created_at`。
2. **工程化一键启动**：在根目录运行 `docker-compose up -d`，预期所有容器处于 `Up` 或 `healthy` 状态，浏览器访问前端页面不报错，后端接口 `/api/common/health` 正常返回。
3. **图表渲染与响应式**：打开工作台页面，4 个图表均正常渲染；缩放到 `375px` 宽度时，无水平滚动条。

**失败判定与回退路径**：任一硬断言未通过即视为该 Task 验收失败，应停止推进，输出失败点（含失败断言编号、实际结果与预期差异）并等待人类确认。
