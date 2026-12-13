-- =====================================================================
-- ECops 切片5：实验导出
-- V5__experiment_export_schema.sql
-- 内容：experiment_run 实验运行记录表
--
-- 约定：逻辑外键不建物理外键；时间 datetime；每表统一审计字段；
--       布尔 tinyint(1) 且 is_ 前缀。
-- 说明：CSV 导出字段为
--       task_id,task_name,duration_ms,token_cost,status,created_at
-- =====================================================================

CREATE TABLE experiment_run
(
    id          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    batch       VARCHAR(64) NOT NULL COMMENT '实验批次号',
    task_id     BIGINT      DEFAULT NULL COMMENT '任务ID（逻辑外键 -> agent_task.id）',
    task_name   VARCHAR(100) DEFAULT NULL COMMENT '任务名称',
    duration_ms BIGINT      DEFAULT NULL COMMENT '任务耗时（毫秒）',
    token_cost  BIGINT      DEFAULT NULL COMMENT 'Token 消耗量',
    status      VARCHAR(16) DEFAULT NULL COMMENT '任务状态：SUCCESS/PENDING_MANUAL/FAILED',
    created_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by  BIGINT      DEFAULT NULL COMMENT '创建人',
    updated_by  BIGINT      DEFAULT NULL COMMENT '更新人',
    is_deleted  TINYINT(1)  NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
    PRIMARY KEY (id),
    KEY idx_experiment_run_batch (batch),
    KEY idx_experiment_run_task_id (task_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='实验运行记录表';
