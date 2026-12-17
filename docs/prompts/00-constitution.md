# ECops 项目全局宪法（所有任务必须遵守）

## 1. 项目定位与约束

单人本科毕业设计，Monorepo 单仓库。前端 Vue3 + Vite + Element Plus；后端 Java 21 + Spring Boot 3.2 + MyBatis-Plus。系统核心为“6 个执行 Agent + 2 个编排角色（Planner/Reviewer）”的订单异常协同与商品运营辅助系统。所有内容不得扩展为生产级/企业级方案。

最终保留并演示的功能：

1. 订单异常 E1~E5 协同处理（主演示）；
2. ProductOpsAgent 商品运营诊断（补货、上下架、调价、优惠券投放、文案草稿建议）；
3. 优惠券最小闭环（模板、发放、我的优惠券、审批发券）；
4. 库存查询/调整/流水与预警；
5. 后台订单列表/详情/发货/取消；
6. 前台购物闭环：商品列表/详情、分类、搜索、加入购物车、立即购买、购物车管理、多商品确认订单、Mock 支付、我的订单、个人中心、地址簿、消息中心；
7. 后台消息管理：按用户定向发送、向全部普通用户群发、发送记录查看；
8. 运行快照回放。

## 2. 硬禁止清单（不得生成、不得建议、不得预留扩展点）

- 外部集成禁止：不接真实支付生产、真实物流 API、真实短信、云 OSS、RAG 知识库。
- 架构模式禁止：不做微服务、不引入工作流引擎、不做多租户（禁止 `tenant_id`）、不使用 K8s、MQ、分布式事务。
- Agent 数量禁止：固定 6 个执行 Agent（OrderAgent、InventoryAgent、LogisticsAgent、RiskAgent、ServiceAgent、ProductOpsAgent）+ 2 个编排角色（Planner、Reviewer），禁止合并、减少或新增。
- ProductOpsAgent 红线：只能查询并输出建议/草稿，不得直接改价、上下架、发券、改库存、改订单；其建议不得覆盖资金安全、库存准确、履约时效、客户体验类结论。
- 通信方式禁止：禁用 WebSocket；进度用 SSE；审批用 REST。
- 业务范围禁止：促销仅优惠券；权限仅 RBAC 菜单 + 按钮级；采购仅保留表结构不生成前端页面；不做品牌管理、标签管理、首页装修、AI 配置页、独立手机版、文件上传/图片管理、完整售后 RMA、复杂满减叠加、秒杀/会员/直播/推荐榜单。

## 3. 架构与命名规范

- 仓库结构：单仓库，仅包含 `backend/`、`frontend/`、`docs/`、`scripts/` 四个顶层目录。
- 后端包名：根包固定 `com.ecops`，禁止平行根包、禁止多 module。
- 包内分层：`controller/service/mapper/entity/dto/config`；禁止跨层直接依赖（controller 不可直连 mapper）。
- 数据库命名：表名全小写 snake*case 单数，禁止 `t*`前缀；主键统一`id bigint auto_increment`。
- 数据库实例命名：开发库 `ecops_dev`，演示库 `ecops_demo`，禁止无后缀裸名。
- 前端适配：Portal 响应式 H5；Admin/Agent 以 PC 宽屏优先。

## 4. 核心技术决策

- 库存三段式：下单预占 → 支付扣减（E1 触发）→ 失败释放，必须完整实现。
- 多商品下单：支持 `items` 多商品合并一笔订单；在同一事务内逐项预占库存，任一失败整体回滚；订单仍写 `order` + 多条 `order_item`；E1 异常粒度仍按 `order_no`。
- 库存模型：单仓；不做多仓调拨策略引擎；`TRANSFER_STOCK` 简化为库存补入/人工调拨调整，写 `stock_flow` 并调整库存，必须审批。
- 商品模型：SPU/SKU 两级；`category`、`spu`、`sku` 扩展字段（含 `spec_attrs`）、优惠券最小表、地址簿、购物车、消息表统一在 V2 建表，不再新增零散建表脚本。
- 支付网关：`PaymentProvider`，`@ConditionalOnProperty` 启动级切换 Mock/Alipay，默认 mock。
- LLM 调用：直接 HTTP 调 DeepSeek 兼容 API；禁用 Function Calling；LLM 输出结构化 JSON，由 Java 解析执行。
- 冲突仲裁：代码规则优先（资金安全 > 库存准确 > 履约时效 > 客户体验 > 运营建议），LLM 只生成解释文案。
- ProductOpsAgent：只输出建议/草稿，不产生自动写操作；执行由后台 CRUD 或原审批链路处理。
- 地址簿与订单快照并存：`user_address` 供个人中心维护和下单预填；订单仍写 `receiver_name/receiver_phone/receiver_address` 快照，历史订单不受地址簿后续修改影响。
- 消息中心：订单、支付、发货、取消、异常、发券、后台手动发消息写入 `user_message`；消息写入与业务同事务提交/回滚，不改变原业务状态流转逻辑。

## 5. API 契约

- 统一返回：`Result<T>{code, message, data}`，成功 `code=0`。
- 分页：请求 `pageNum/pageSize`，返回 `records/total/pageNum/pageSize`。
- 路径前缀：`/api`，分 `/auth`、`/portal`、`/admin`、`/agent`、`/callback`。
- 鉴权头：Sa-Token 默认 header `satoken`，不改成 Bearer；白名单至少含登录/注册、健康检查、支付宝回调、`/api/portal/categories`、`/api/portal/products`、`/api/portal/products/**`。
- 前台购物车、下单、我的订单、地址、消息、优惠券接口均需登录，用户 ID 一律从 Sa-Token 获取并校验归属。

## 6. 数据库规范

- 字段类型：金额 `decimal(12,2)`，时间 `datetime`，布尔 `tinyint(1)` 且命名 `is_xxx`。
- 审计字段：必须包含 `created_at`、`updated_at`、`created_by`、`updated_by`，软删除 `is_deleted`。
- 迁移脚本：Flyway 命名 `V{序号}__{描述}.sql`。
- 本地单人开发库例外约定：本项目当前仅单人开发、演示库 `ecops_dev` 可随时清空重建。与原电商核心域强关联的新增表/字段（`sku.spec_attrs`、`user_address`、`cart_item`、`user_message` 等）以及 RBAC 演示种子（V6）允许原地整合到现有 V2/V2.1/V6 脚本，改完后执行 `DROP DATABASE ecops_dev` 重建并由 Flyway 全量重跑；共享/生产环境禁止回改已执行脚本。
- 数据库抉择规则：新增数据类别若与原库已有表关联紧密（如 `cart_item` 关联 `sys_user/sku/stock/order`、`user_message` 关联 `sys_user/order/user_coupon`），并入原核心脚本并清库重建；若无关联或关联性很弱，则独立新建迁移脚本，不混入原核心脚本。
- 数据与结构分离：DDL 与种子数据分脚本；大批量演示数据用独立脚本或生成器，不在运行时随机生成。

## 7. AI 输出与越界规则

- 改动范围：只改本次任务清单指定的文件，禁止擅自新建未列出的表、类、依赖。
- 输出附带项：每次输出代码后必须附带：1. 改动文件清单；2. 可执行的验收命令。
  - 验收命令格式：可直接复制执行的终端命令（示例：`cd backend && mvn -q -DskipTests package` 或 `cd frontend && npm run build`），并注明预期结果。
- 越界判断自检（强制前置）：输出代码前必须列出自检结果：是否新增表/类/依赖？是否修改任务清单外文件？是否引入硬禁止项？任一为“是”时，需先说明影响并等待人类确认，不得自行补全。
