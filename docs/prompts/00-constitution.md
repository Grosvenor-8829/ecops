# ECops 项目全局宪法（所有任务必须遵守）

## 1. 项目定位与约束

单人本科毕业设计，采用 Monorepo 单仓库架构。技术栈固定为：前端 Vue3 + Vite + Element Plus；后端 Java 21 + Spring Boot 3.2 + MyBatis-Plus。系统核心为“5 执行 Agent + 2 编排角色（Planner/Reviewer）”的订单异常协同系统。所有生成内容必须严格服务于该定位，不得扩展为生产级或企业级方案。

## 2. 硬禁止清单（不得生成、不得建议、不得预留扩展点，违者视为越界）

- **外部集成禁止**：不接入真实支付生产环境、真实物流 API、真实短信服务、云 OSS、RAG 知识库。
- **架构模式禁止**：不做微服务拆分、不引入工作流引擎、不做多租户（禁止任何 `tenant_id` 字段）、不使用 K8s、不使用 MQ、不使用分布式事务。
- **Agent 数量禁止**：固定 5 个执行 Agent + 2 个编排角色（Planner/Reviewer），禁止合并、减少或新增 Agent 角色。
- **通信方式禁止**：禁用 WebSocket；进度推送统一用 SSE；审批交互统一用 REST。
- **业务范围禁止**：促销仅实现优惠券一种形式；权限仅实现 RBAC 菜单 + 按钮级控制；采购仅保留数据库表结构，不生成前端页面。

## 3. 架构与命名规范

- **仓库结构**：单仓库，仅包含 `backend/`、`frontend/`、`docs/`、`scripts/` 四个顶层目录。
- **后端包名**：根包固定为 `com.ecops`，禁止新建平行根包，禁止拆分为多 module。
- **包内分层与依赖**：包内严格按 `controller/service/mapper/entity/dto/config` 分层；禁止跨层直接依赖（如 controller 不可直连 mapper，必须经过 service 层）。
- **数据库命名**：表名全小写 snake*case 单数，禁止加 `t*`前缀；主键统一为`id bigint auto_increment`。
- **前端适配**：前台（Portal）必须响应式适配 H5（手机端）；后台（Admin/Agent）以 PC 宽屏优先。

## 4. 核心技术决策

- **库存三段式**：下单预占 → 支付扣减（E1 异常在此触发）→ 失败释放，三阶段必须完整实现。
- **支付网关**：定义 `PaymentProvider` 接口，通过 `@ConditionalOnProperty` 实现 Mock 与 Alipay 沙箱的启动级切换。
- **LLM 调用**：直接通过 HTTP 调用 DeepSeek 兼容 API；禁用 Function Calling；LLM 必须输出结构化 JSON，由 Java 代码解析并执行。
- **冲突仲裁**：代码规则优先（如库存不足时调拨优先于退款），LLM 仅负责生成解释文案，不参与决策。

## 5. API 契约

- **统一返回**：`Result<T>{code, message, data}`，成功时 `code=0`。
- **分页规范**：请求参数 `pageNum/pageSize`，返回字段 `records/total/pageNum/pageSize`。
- **路径前缀**：统一 `/api`，分为 `/auth`、`/portal`、`/admin`、`/agent`、`/callback`。

## 6. 数据库规范

- **字段类型**：金额用 `decimal(12,2)`，时间用 `datetime`，布尔用 `tinyint(1)` 且命名 `is_xxx`。
- **审计字段**：必须包含 `created_at`、`updated_at`、`created_by`、`updated_by`，软删除用 `is_deleted`。
- **迁移脚本**：Flyway 脚本命名格式为 `V{序号}__{描述}.sql`。
- - **数据库命名**：开发环境库名固定为 `ecops_dev`，演示/生产环境库名固定为 `ecops_demo`，禁止使用无后缀的裸名。

## 7. AI 输出与越界规则

- **改动范围**：只改本次任务清单指定的文件，禁止擅自新建未列出的表、类、依赖。
- **输出附带项**：每次输出代码后，必须附带：1. 改动文件清单；2. 可执行的“验收命令”。
  - **验收命令格式要求**：必须提供可直接复制执行的终端命令（示例格式：`cd backend && mvn -q -DskipTests package` 或 `cd frontend && npm run build`），并注明预期结果。
- **越界判断自检（强制前置）**：输出代码前必须执行自检并列出结果：是否新增表/类/依赖？是否修改任务清单外文件？是否引入硬禁止项？任一为“是”时，需先说明影响并等待人类确认，不得自行补全。
