-- =====================================================================
-- ECops 切片3：多 Agent 编排与大脑
-- V3__agent_orchestration_schema.sql
-- 内容：agent_task / agent_step / tool_call_log 三张编排与执行日志表
--
-- 版本说明：
--   切片2的测试数据使用 V2.1 / V2.2 子版本，实现结构与数据分离；
--   本脚本使用 V3，与切片号对齐。
--
-- 约定：逻辑外键不建物理外键；时间 datetime；
--       布尔 tinyint(1) 且 is_ 前缀；每表统一审计字段。
-- 状态说明：
--   agent_task.status：RUNNING / SUCCESS / FAILED / PENDING_MANUAL
--   agent_step.status：RUNNING / SUCCESS / FAILED / DEGRADED
-- =====================================================================

-- ---------------------------------------------------------------------
-- Agent 任务主表：一次异常协同任务
-- ---------------------------------------------------------------------
CREATE TABLE agent_task
(
    id           BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    order_no     VARCHAR(32) NOT NULL COMMENT '订单号（逻辑外键 -> order.order_no）',
    anomaly_type VARCHAR(8)  NOT NULL COMMENT '异常类型：E1~E5',
    status       VARCHAR(16) NOT NULL DEFAULT 'RUNNING' COMMENT '任务状态：RUNNING/SUCCESS/FAILED/PENDING_MANUAL',
    result_plan  TEXT        DEFAULT NULL COMMENT '最终仲裁方案（Reviewer 输出）',
    created_at   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by   BIGINT      DEFAULT NULL COMMENT '创建人',
    updated_by   BIGINT      DEFAULT NULL COMMENT '更新人',
    is_deleted   TINYINT(1)  NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
    PRIMARY KEY (id),
    KEY idx_agent_task_order_no (order_no),
    KEY idx_agent_task_status (status)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='Agent 任务主表';

-- ---------------------------------------------------------------------
-- Agent 执行步骤表：Planner / 各执行 Agent / Reviewer 的执行记录
-- ---------------------------------------------------------------------
CREATE TABLE agent_step
(
    id             BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    task_id        BIGINT      NOT NULL COMMENT '任务ID（逻辑外键 -> agent_task.id）',
    agent_name     VARCHAR(50) NOT NULL COMMENT 'Agent 名称：Planner/OrderAgent/InventoryAgent/LogisticsAgent/RiskAgent/ServiceAgent/Reviewer',
    status         VARCHAR(16) NOT NULL DEFAULT 'RUNNING' COMMENT '步骤状态：RUNNING/SUCCESS/FAILED/DEGRADED',
    input_context  TEXT        DEFAULT NULL COMMENT '输入上下文',
    output_result  TEXT        DEFAULT NULL COMMENT '输出结果（含 LLM 原始返回/解析失败原文）',
    cost_ms        INT         DEFAULT NULL COMMENT '执行耗时（毫秒）',
    created_at     DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at     DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by     BIGINT      DEFAULT NULL COMMENT '创建人',
    updated_by     BIGINT      DEFAULT NULL COMMENT '更新人',
    is_deleted     TINYINT(1)  NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
    PRIMARY KEY (id),
    KEY idx_agent_step_task_id (task_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='Agent 执行步骤表';

-- ---------------------------------------------------------------------
-- 工具调用日志表：Agent 调用本地工具方法的入参与返回
-- ---------------------------------------------------------------------
CREATE TABLE tool_call_log
(
    id         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    step_id    BIGINT       NOT NULL COMMENT '步骤ID（逻辑外键 -> agent_step.id）',
    tool_name  VARCHAR(100) NOT NULL COMMENT '工具名称',
    params     TEXT         DEFAULT NULL COMMENT '调用参数（JSON）',
    response   TEXT         DEFAULT NULL COMMENT '工具返回（JSON）',
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by BIGINT       DEFAULT NULL COMMENT '创建人',
    updated_by BIGINT       DEFAULT NULL COMMENT '更新人',
    is_deleted TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
    PRIMARY KEY (id),
    KEY idx_tool_call_log_step_id (step_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='工具调用日志表';
