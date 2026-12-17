# 模块 05：切片5 - 实验导出与报表收尾

## 🎯 本切片 Task List（按顺序逐项执行）

- [ ] Task 1: [后端] 编写 Flyway V5 迁移脚本，创建 `experiment_run` 表，并实现 CSV 导出 API。
- [ ] Task 2: [工程化] 编写 `docker-compose.yml`（mysql、redis、backend、frontend）与 GitHub Actions CI。
- [ ] Task 3: [前端] 开发后台工作台 `Workbench.vue`，4 个 ECharts 图表接真实统计接口。
- [ ] Task 4: [前端] 全站 H5 响应式微调与溢出修复。

## ⚠️ 执行与交互规则

1. 单步推进；完成后等待确认。
2. 开始前输出“未引入硬禁止项，未越界”；越界停止。
3. 以底部硬性断言为准。

## 🛠️ Part A：后端与工程化任务

### 1. 实验数据导出 (Task 1)

- Flyway V5：创建 `experiment_run` 表，沿用既有命名规范。
- `ExportService`：`GET /api/agent/experiments/{batch}/export`。
- CSV：`text/csv`；`Content-Disposition: attachment; filename=experiment_{batch}.csv`；表头固定 `task_id,task_name,duration_ms,token_cost,status,created_at`；字段缺失空字符串；批次不存在 404，无权限 403；错误响应不得为 CSV。

### 2. 工程化 (Task 2)

- Docker Compose：服务 `mysql:8.0`、`redis:7`、`backend`、`frontend`；网络 `ecops-network`；mysql 健康检查，backend `depends_on: condition: service_healthy`。
- Node 版本统一 Node 20+：Docker 使用 `node:20-alpine`；CI 使用 `node-version: '20'`；Java 21。
- GitHub Actions：`.github/workflows/ci.yml`；push main / PR main；Checkout → Java 21 → `cd backend && mvn clean compile` → Node 20 → `cd frontend && npm install && npm run build`；任一步失败即失败。

---

## 🎨 Part B：前端任务

### 1. 后台工作台 (Task 3)

- `src/views/admin/Workbench.vue`：4 个固定图表：
  - 销售额趋势（折线）
  - 订单状态分布（饼图）
  - 库存预警 TOP10（柱状）
  - Agent 任务完成率（仪表盘）
- **必须调用 `GET /api/admin/dashboard/stats`**，删除 mock 和 `// TODO: 替换为真实 API`。
- 图表宽度 `375px` 不横向溢出；注册 `resize` 监听调用 `chart.resize()`。

### 2. 响应式微调 (Task 4)

- 检查 `OrderConfirm.vue`、`MyOrders.vue` 等；视口 375px/414px。
- 无水平滚动条；文本 `text-overflow: ellipsis`；关键购买/结算按钮高度 ≥40px，页面无横向滚动。

---

## 🧪 验收命令（硬断言）

1. 后端导出：`curl` 访问导出接口，状态 200，第一行固定表头。
2. 工程化：`docker-compose up -d`，容器 Up/healthy，前端可访问，`/api/common/health` 正常。
3. 图表：工作台 4 图正常渲染；375px 无水平滚动条；页面无 mock TODO。
4. `cd backend && mvn clean compile`、`cd frontend && npm run build` 通过。

**失败判定**：任一硬断言未通过即失败，输出失败点并等待确认。
