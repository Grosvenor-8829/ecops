-- =====================================================================
-- ECops 切片4：审批闭环与事件回放
-- V4__approval_replay_schema.sql
-- 内容：agent_approval / run_snapshot / run_snapshot_event 三张表
--
-- 约定：逻辑外键不建物理外键；时间 datetime；
--       布尔 tinyint(1) 且 is_ 前缀；每表统一审计字段。
-- 关键约束：
--   agent_approval.action_id 唯一，作为审批执行的幂等键。
-- 状态说明：
--   agent_approval.status：PENDING / APPROVED / REJECTED / EXECUTING / SUCCESS / FAILED
-- =====================================================================

-- ---------------------------------------------------------------------
-- Agent 审批表：冲突仲裁后产生的待审批动作及执行状态
-- ---------------------------------------------------------------------
CREATE TABLE agent_approval
(
    id          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    action_id   VARCHAR(64) NOT NULL COMMENT '审批动作唯一标识（幂等键）',
    task_id     BIGINT      NOT NULL COMMENT '任务ID（逻辑外键 -> agent_task.id）',
    action_type VARCHAR(32) NOT NULL COMMENT '动作类型，如 STOCK_TRANSFER/STOCK_REPLENISH/REFUND',
    status      VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT '审批状态：PENDING/APPROVED/REJECTED/EXECUTING/SUCCESS/FAILED',
    created_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by  BIGINT      DEFAULT NULL COMMENT '创建人',
    updated_by  BIGINT      DEFAULT NULL COMMENT '更新人',
    is_deleted  TINYINT(1)  NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
    PRIMARY KEY (id),
    UNIQUE KEY uk_agent_approval_action_id (action_id),
    KEY idx_agent_approval_task_id (task_id),
    KEY idx_agent_approval_status (status)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='Agent 审批表';

-- ---------------------------------------------------------------------
-- 运行快照表：一次任务执行对应一份快照，作为回放的数据容器
-- ---------------------------------------------------------------------
CREATE TABLE run_snapshot
(
    id         BIGINT     NOT NULL AUTO_INCREMENT COMMENT '主键',
    task_id    BIGINT     NOT NULL COMMENT '任务ID（逻辑外键 -> agent_task.id）',
    created_at DATETIME   NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME   NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by BIGINT     DEFAULT NULL COMMENT '创建人',
    updated_by BIGINT     DEFAULT NULL COMMENT '更新人',
    is_deleted TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
    PRIMARY KEY (id),
    KEY idx_run_snapshot_task_id (task_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='运行快照表';

-- ---------------------------------------------------------------------
-- 快照事件表：按时间顺序记录任务执行事件，供回放控制条消费
-- ---------------------------------------------------------------------
CREATE TABLE run_snapshot_event
(
    id          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    snapshot_id BIGINT      NOT NULL COMMENT '快照ID（逻辑外键 -> run_snapshot.id）',
    task_id     BIGINT      NOT NULL COMMENT '任务ID（逻辑外键 -> agent_task.id）',
    event_type  VARCHAR(32) NOT NULL COMMENT '事件类型，如 STEP/DONE/ERROR/APPROVAL/EXEC_RESULT',
    payload     TEXT        DEFAULT NULL COMMENT '事件负载（JSON，含状态快照）',
    created_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by  BIGINT      DEFAULT NULL COMMENT '创建人',
    updated_by  BIGINT      DEFAULT NULL COMMENT '更新人',
    is_deleted  TINYINT(1)  NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
    PRIMARY KEY (id),
    KEY idx_run_snapshot_event_task_id (task_id),
    KEY idx_run_snapshot_event_snapshot_id (snapshot_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='快照事件表';
