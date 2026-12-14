-- =====================================================================
-- ECops 切片1：地基与骨架
-- V1__init_schema.sql
-- 内容：RBAC 基础表（sys_user / sys_role / sys_menu / sys_role_menu）与 Agent 定义表（agent_def）
-- 约定：主键 id bigint auto_increment；逻辑外键不建物理外键；
--       金额 decimal(12,2)；时间 datetime；布尔 tinyint(1) 且 is_ 前缀；
--       公共审计字段 created_at / updated_at / created_by / updated_by / is_deleted。
-- =====================================================================

-- ---------------------------------------------------------------------
-- 系统用户表
-- ---------------------------------------------------------------------
CREATE TABLE sys_user
(
    id         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    username   VARCHAR(50)  NOT NULL COMMENT '登录账号',
    password   VARCHAR(100) NOT NULL COMMENT '密码（BCrypt 加密存储）',
    nickname   VARCHAR(50)  DEFAULT NULL COMMENT '昵称',
    phone      VARCHAR(20)  DEFAULT NULL COMMENT '手机号',
    email      VARCHAR(100) DEFAULT NULL COMMENT '邮箱',
    role_id    BIGINT       DEFAULT NULL COMMENT '角色ID（逻辑外键 -> sys_role.id）',
    is_enabled TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '是否启用：1是 0否',
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by BIGINT       DEFAULT NULL COMMENT '创建人',
    updated_by BIGINT       DEFAULT NULL COMMENT '更新人',
    is_deleted TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
    PRIMARY KEY (id),
    UNIQUE KEY uk_sys_user_username (username),
    KEY idx_sys_user_role_id (role_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='系统用户表';

-- ---------------------------------------------------------------------
-- 系统角色表
-- ---------------------------------------------------------------------
CREATE TABLE sys_role
(
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    role_code   VARCHAR(50)  NOT NULL COMMENT '角色编码，如 ADMIN / OPERATOR / USER',
    role_name   VARCHAR(50)  NOT NULL COMMENT '角色名称',
    description VARCHAR(200) DEFAULT NULL COMMENT '角色描述',
    is_enabled  TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '是否启用：1是 0否',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by  BIGINT       DEFAULT NULL COMMENT '创建人',
    updated_by  BIGINT       DEFAULT NULL COMMENT '更新人',
    is_deleted  TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
    PRIMARY KEY (id),
    UNIQUE KEY uk_sys_role_code (role_code)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='系统角色表';

-- ---------------------------------------------------------------------
-- 系统菜单/权限表（RBAC 菜单 + 按钮级权限）
-- ---------------------------------------------------------------------
CREATE TABLE sys_menu
(
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    parent_id   BIGINT       NOT NULL DEFAULT 0 COMMENT '父菜单ID，0 表示顶级（逻辑外键 -> sys_menu.id）',
    menu_name   VARCHAR(50)  NOT NULL COMMENT '菜单名称',
    menu_type   TINYINT      NOT NULL DEFAULT 2 COMMENT '菜单类型：1目录 2菜单 3按钮',
    path        VARCHAR(200) DEFAULT NULL COMMENT '前端路由路径',
    component   VARCHAR(200) DEFAULT NULL COMMENT '前端组件路径',
    permission  VARCHAR(100) DEFAULT NULL COMMENT '权限标识，按钮级控制使用，如 admin:user:add',
    icon        VARCHAR(100) DEFAULT NULL COMMENT '菜单图标',
    sort_order  INT          NOT NULL DEFAULT 0 COMMENT '排序值，越小越靠前',
    is_visible  TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '是否可见：1是 0否',
    is_enabled  TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '是否启用：1是 0否',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by  BIGINT       DEFAULT NULL COMMENT '创建人',
    updated_by  BIGINT       DEFAULT NULL COMMENT '更新人',
    is_deleted  TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
    PRIMARY KEY (id),
    KEY idx_sys_menu_parent_id (parent_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='系统菜单/权限表';

-- ---------------------------------------------------------------------
-- 角色菜单关联表（RBAC 角色授权）
-- ---------------------------------------------------------------------
CREATE TABLE sys_role_menu
(
    id         BIGINT   NOT NULL AUTO_INCREMENT COMMENT '主键',
    role_id    BIGINT   NOT NULL COMMENT '角色ID（逻辑外键 -> sys_role.id）',
    menu_id    BIGINT   NOT NULL COMMENT '菜单ID（逻辑外键 -> sys_menu.id）',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_sys_role_menu_role_menu (role_id, menu_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='角色菜单关联表';

-- ---------------------------------------------------------------------
-- Agent 定义表（固定 6 个执行 Agent + 2 个编排角色）
-- 本表仅存储角色注册信息，不参与异常判定与仲裁决策。
-- ---------------------------------------------------------------------
CREATE TABLE agent_def
(
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    agent_code  VARCHAR(50)  NOT NULL COMMENT 'Agent 编码：ORDER/INVENTORY/LOGISTICS/RISK/SERVICE/PRODUCT_OPS/PLANNER/REVIEWER',
    agent_name  VARCHAR(50)  NOT NULL COMMENT 'Agent 名称',
    agent_type  VARCHAR(20)  NOT NULL COMMENT '类型：EXECUTOR 执行 Agent / ORCHESTRATOR 编排角色',
    description VARCHAR(500) DEFAULT NULL COMMENT '职责说明',
    is_enabled  TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '是否启用：1是 0否',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by  BIGINT       DEFAULT NULL COMMENT '创建人',
    updated_by  BIGINT       DEFAULT NULL COMMENT '更新人',
    is_deleted  TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
    PRIMARY KEY (id),
    UNIQUE KEY uk_agent_def_code (agent_code)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='Agent 定义表';
