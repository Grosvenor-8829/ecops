-- =====================================================================
-- ECops 切片2：电商核心与异常发现
-- V2__core_business_schema.sql
-- 内容：分类、SPU、SKU、订单、订单明细、库存、库存流水、异常记录、
--       物流轨迹、支付流水、退款记录、优惠券模板、用户优惠券、操作日志
-- 约定：逻辑外键不建物理外键；金额 decimal(12,2)；时间 datetime；
--       布尔 tinyint(1) 且 is_ 前缀；每表统一审计字段
--       （operation_log 按最小字段集仅保留 created_at）。
-- 命名：唯一约束统一 uk_ 前缀，普通索引统一 idx_ 前缀。
-- 注意：order 为 MySQL 保留字，DDL 与后续 SQL 均需使用反引号。
-- =====================================================================

-- ---------------------------------------------------------------------
-- 商品分类表
-- ---------------------------------------------------------------------
CREATE TABLE category
(
    id         BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    parent_id  BIGINT      NOT NULL DEFAULT 0 COMMENT '父分类ID，0 表示顶级（逻辑外键 -> category.id）',
    name       VARCHAR(50) NOT NULL COMMENT '分类名称',
    sort       INT         NOT NULL DEFAULT 0 COMMENT '排序值，越小越靠前',
    status     TINYINT     NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',
    created_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by BIGINT      DEFAULT NULL COMMENT '创建人',
    updated_by BIGINT      DEFAULT NULL COMMENT '更新人',
    is_deleted TINYINT(1)  NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
    PRIMARY KEY (id),
    KEY idx_category_parent_id (parent_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='商品分类表';

-- ---------------------------------------------------------------------
-- 商品 SPU 表
-- ---------------------------------------------------------------------
CREATE TABLE spu
(
    id                BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    category_id       BIGINT       NOT NULL COMMENT '分类ID（逻辑外键 -> category.id）',
    spu_name          VARCHAR(100) NOT NULL COMMENT '商品名称',
    subtitle          VARCHAR(200) DEFAULT NULL COMMENT '副标题/卖点',
    description       TEXT COMMENT '商品描述',
    status            TINYINT      NOT NULL DEFAULT 0 COMMENT '状态：0下架 1上架',
    cover_placeholder VARCHAR(100) DEFAULT NULL COMMENT '封面静态占位标识（不做文件上传）',
    created_at        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by        BIGINT       DEFAULT NULL COMMENT '创建人',
    updated_by        BIGINT       DEFAULT NULL COMMENT '更新人',
    is_deleted        TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
    PRIMARY KEY (id),
    KEY idx_spu_category_id (category_id),
    KEY idx_spu_status (status)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='商品SPU表';

-- ---------------------------------------------------------------------
-- 商品 SKU 表
-- ---------------------------------------------------------------------
CREATE TABLE sku
(
    id         BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键（即 skuId）',
    spu_id     BIGINT         NOT NULL COMMENT 'SPU ID（逻辑外键 -> spu.id）',
    sku_code   VARCHAR(64)    NOT NULL COMMENT 'SKU 编码',
    sku_name   VARCHAR(100)   NOT NULL COMMENT 'SKU 名称',
    spec_name  VARCHAR(100)   DEFAULT NULL COMMENT '规格名称，如 颜色/容量',
    spec_attrs TEXT           DEFAULT NULL COMMENT '规格属性JSON数组，如[{"name":"颜色","value":"曜石黑"}]',
    price      DECIMAL(12, 2) NOT NULL COMMENT '商品单价',
    status     TINYINT        NOT NULL DEFAULT 0 COMMENT '状态：0下架 1上架',
    created_at DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by BIGINT         DEFAULT NULL COMMENT '创建人',
    updated_by BIGINT         DEFAULT NULL COMMENT '更新人',
    is_deleted TINYINT(1)     NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
    PRIMARY KEY (id),
    UNIQUE KEY uk_sku_code (sku_code),
    KEY idx_sku_spu_id (spu_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='商品SKU表';

-- ---------------------------------------------------------------------
-- 订单表
-- ---------------------------------------------------------------------
CREATE TABLE `order`
(
    id               BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    order_no         VARCHAR(32)    NOT NULL COMMENT '订单号',
    user_id          BIGINT         NOT NULL COMMENT '下单用户ID（逻辑外键 -> sys_user.id）',
    total_amount     DECIMAL(12, 2) NOT NULL DEFAULT 0.00 COMMENT '订单总金额',
    status           TINYINT        NOT NULL DEFAULT 10 COMMENT '订单状态：10待支付 20已支付待发货 30已发货 40已完成 50已取消 60异常',
    paid_at          DATETIME       DEFAULT NULL COMMENT '支付时间',
    receiver_name    VARCHAR(50)    DEFAULT NULL COMMENT '收货人姓名（E4 判定）',
    receiver_phone   VARCHAR(20)    DEFAULT NULL COMMENT '收货人手机号（E4 判定）',
    receiver_address VARCHAR(255)   DEFAULT NULL COMMENT '收货地址（E4 判定）',
    created_at       DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at       DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by       BIGINT         DEFAULT NULL COMMENT '创建人',
    updated_by       BIGINT         DEFAULT NULL COMMENT '更新人',
    is_deleted       TINYINT(1)     NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
    PRIMARY KEY (id),
    UNIQUE KEY uk_order_no (order_no),
    KEY idx_order_user_id (user_id),
    KEY idx_order_status (status)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='订单表';

-- ---------------------------------------------------------------------
-- 订单明细表
-- ---------------------------------------------------------------------
CREATE TABLE order_item
(
    id          BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    order_id    BIGINT         NOT NULL COMMENT '订单ID（逻辑外键 -> order.id）',
    sku_id      BIGINT         NOT NULL COMMENT '商品SKU ID（逻辑外键 -> sku.id）',
    quantity    INT            NOT NULL COMMENT '购买数量',
    price       DECIMAL(12, 2) NOT NULL COMMENT '下单时单价',
    total_price DECIMAL(12, 2) NOT NULL COMMENT '明细总价',
    created_at  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by  BIGINT         DEFAULT NULL COMMENT '创建人',
    updated_by  BIGINT         DEFAULT NULL COMMENT '更新人',
    is_deleted  TINYINT(1)     NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
    PRIMARY KEY (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='订单明细表';

-- ---------------------------------------------------------------------
-- 库存表
-- ---------------------------------------------------------------------
CREATE TABLE stock
(
    id            BIGINT     NOT NULL AUTO_INCREMENT COMMENT '主键',
    sku_id        BIGINT     NOT NULL COMMENT '商品SKU ID（逻辑外键 -> sku.id）',
    available_qty INT        NOT NULL DEFAULT 0 COMMENT '可用库存',
    locked_qty    INT        NOT NULL DEFAULT 0 COMMENT '预占库存',
    version       INT        NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    created_at    DATETIME   NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at    DATETIME   NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by    BIGINT     DEFAULT NULL COMMENT '创建人',
    updated_by    BIGINT     DEFAULT NULL COMMENT '更新人',
    is_deleted    TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
    PRIMARY KEY (id),
    UNIQUE KEY uk_stock_sku_id (sku_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='库存表';

-- ---------------------------------------------------------------------
-- 库存流水表
-- ---------------------------------------------------------------------
CREATE TABLE stock_flow
(
    id         BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    sku_id     BIGINT      NOT NULL COMMENT '商品SKU ID（逻辑外键 -> sku.id）',
    order_no   VARCHAR(32) NOT NULL COMMENT '订单号（逻辑外键 -> order.order_no）',
    biz_type   VARCHAR(16) NOT NULL COMMENT '业务类型：LOCK-预占 DEDUCT-扣减 RELEASE-释放 ADJUST-人工调整 TRANSFER_ADJUST-调拨/补入调整',
    change_qty INT         NOT NULL COMMENT '本段变更数量',
    before_qty INT         NOT NULL COMMENT '变更前可用库存',
    after_qty  INT         NOT NULL COMMENT '变更后可用库存',
    created_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by BIGINT      DEFAULT NULL COMMENT '创建人',
    updated_by BIGINT      DEFAULT NULL COMMENT '更新人',
    is_deleted TINYINT(1)  NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
    PRIMARY KEY (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='库存流水表';

-- ---------------------------------------------------------------------
-- 订单异常记录表
-- ---------------------------------------------------------------------
CREATE TABLE order_anomaly
(
    id           BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    order_no     VARCHAR(32) NOT NULL COMMENT '订单号（逻辑外键 -> order.order_no）',
    anomaly_type VARCHAR(8)  NOT NULL COMMENT '异常类型：E1扣减失败 E2发货超时 E3物流停滞 E4地址异常 E5退款未回滚',
    status       TINYINT     NOT NULL DEFAULT 0 COMMENT '处理状态：0未处理 1处理中 2已解决',
    detect_time  DATETIME    NOT NULL COMMENT '检测时间',
    created_at   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by   BIGINT      DEFAULT NULL COMMENT '创建人',
    updated_by   BIGINT      DEFAULT NULL COMMENT '更新人',
    is_deleted   TINYINT(1)  NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
    PRIMARY KEY (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='订单异常记录表';

-- ---------------------------------------------------------------------
-- 物流轨迹表（E3 判定数据来源）
-- ---------------------------------------------------------------------
CREATE TABLE logistics_track
(
    id            BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    order_no      VARCHAR(32) NOT NULL COMMENT '订单号（逻辑外键 -> order.order_no）',
    status        VARCHAR(32) NOT NULL COMMENT '物流状态，如 运输中',
    last_track_at DATETIME    DEFAULT NULL COMMENT '最新轨迹时间',
    created_at    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by    BIGINT      DEFAULT NULL COMMENT '创建人',
    updated_by    BIGINT      DEFAULT NULL COMMENT '更新人',
    is_deleted    TINYINT(1)  NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
    PRIMARY KEY (id),
    UNIQUE KEY uk_logistics_order_no (order_no)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='物流轨迹表';

-- ---------------------------------------------------------------------
-- 支付流水表（E1 判定数据来源）
-- ---------------------------------------------------------------------
CREATE TABLE payment_record
(
    id         BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    order_no   VARCHAR(32)    NOT NULL COMMENT '订单号（逻辑外键 -> order.order_no）',
    pay_no     VARCHAR(64)    NOT NULL COMMENT '支付流水号',
    status     VARCHAR(16)    NOT NULL COMMENT '支付状态：SUCCESS/FAIL',
    amount     DECIMAL(12, 2) NOT NULL COMMENT '支付金额',
    created_at DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by BIGINT         DEFAULT NULL COMMENT '创建人',
    updated_by BIGINT         DEFAULT NULL COMMENT '更新人',
    is_deleted TINYINT(1)     NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
    PRIMARY KEY (id),
    KEY idx_order_no (order_no)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='支付流水表';

-- ---------------------------------------------------------------------
-- 退款记录表（E5 判定数据来源）
-- ---------------------------------------------------------------------
CREATE TABLE refund_record
(
    id         BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    order_no   VARCHAR(32)    NOT NULL COMMENT '订单号（逻辑外键 -> order.order_no）',
    refund_no  VARCHAR(64)    NOT NULL COMMENT '退款流水号',
    status     VARCHAR(16)    NOT NULL COMMENT '退款状态：SUCCESS/FAIL',
    amount     DECIMAL(12, 2) NOT NULL COMMENT '退款金额',
    created_at DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by BIGINT         DEFAULT NULL COMMENT '创建人',
    updated_by BIGINT         DEFAULT NULL COMMENT '更新人',
    is_deleted TINYINT(1)     NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
    PRIMARY KEY (id),
    KEY idx_order_no (order_no)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='退款记录表';

-- ---------------------------------------------------------------------
-- 优惠券模板表
-- ---------------------------------------------------------------------
CREATE TABLE coupon_template
(
    id         BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    name       VARCHAR(100)   NOT NULL COMMENT '优惠券名称',
    amount     DECIMAL(12, 2) NOT NULL COMMENT '优惠金额',
    threshold  DECIMAL(12, 2) NOT NULL DEFAULT 0.00 COMMENT '使用门槛金额',
    total_qty  INT            NOT NULL DEFAULT 0 COMMENT '发行总量',
    issued_qty INT            NOT NULL DEFAULT 0 COMMENT '已发行数量',
    status     TINYINT        NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',
    created_at DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by BIGINT         DEFAULT NULL COMMENT '创建人',
    updated_by BIGINT         DEFAULT NULL COMMENT '更新人',
    is_deleted TINYINT(1)     NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
    PRIMARY KEY (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='优惠券模板表';

-- ---------------------------------------------------------------------
-- 用户优惠券表
-- ---------------------------------------------------------------------
CREATE TABLE user_coupon
(
    id                 BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id            BIGINT      NOT NULL COMMENT '用户ID（逻辑外键 -> sys_user.id）',
    coupon_template_id BIGINT      NOT NULL COMMENT '优惠券模板ID（逻辑外键 -> coupon_template.id）',
    status             VARCHAR(16) NOT NULL DEFAULT 'UNUSED' COMMENT '状态：UNUSED/USED/EXPIRED',
    source             VARCHAR(32) NOT NULL COMMENT '来源：AGENT_COMPENSATION/MANUAL',
    received_at        DATETIME    DEFAULT NULL COMMENT '领取时间',
    used_at            DATETIME    DEFAULT NULL COMMENT '使用时间',
    created_at         DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at         DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by         BIGINT      DEFAULT NULL COMMENT '创建人',
    updated_by         BIGINT      DEFAULT NULL COMMENT '更新人',
    is_deleted         TINYINT(1)  NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
    PRIMARY KEY (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='用户优惠券表';

-- ---------------------------------------------------------------------
-- 用户收货地址表（个人中心地址簿，下单时快照写入 order.receiver_*）
-- ---------------------------------------------------------------------
CREATE TABLE user_address
(
    id               BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id          BIGINT       NOT NULL COMMENT '用户ID（逻辑外键 -> sys_user.id）',
    receiver_name    VARCHAR(50)  NOT NULL COMMENT '收货人姓名',
    receiver_phone   VARCHAR(20)  NOT NULL COMMENT '收货人手机号',
    receiver_address VARCHAR(255) NOT NULL COMMENT '收货地址',
    is_default       TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否默认地址：1是 0否',
    created_at       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by       BIGINT       DEFAULT NULL COMMENT '创建人',
    updated_by       BIGINT       DEFAULT NULL COMMENT '更新人',
    is_deleted       TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
    PRIMARY KEY (id),
    KEY idx_user_address_user_id (user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='用户收货地址表';

-- ---------------------------------------------------------------------
-- 用户购物车表（每个用户同一 SKU 仅一条有效记录，逻辑唯一由服务层保证）
-- ---------------------------------------------------------------------
CREATE TABLE cart_item
(
    id         BIGINT     NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id    BIGINT     NOT NULL COMMENT '用户ID（逻辑外键 -> sys_user.id）',
    sku_id     BIGINT     NOT NULL COMMENT 'SKU ID（逻辑外键 -> sku.id）',
    quantity   INT        NOT NULL DEFAULT 1 COMMENT '购买数量',
    created_at DATETIME   NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME   NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by BIGINT     DEFAULT NULL COMMENT '创建人',
    updated_by BIGINT     DEFAULT NULL COMMENT '更新人',
    is_deleted TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
    PRIMARY KEY (id),
    KEY idx_cart_item_user_id (user_id),
    KEY idx_cart_item_sku_id (sku_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='用户购物车表';

-- ---------------------------------------------------------------------
-- 用户消息表（前台消息中心，业务写入钩子生成）
-- ---------------------------------------------------------------------
CREATE TABLE user_message
(
    id           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id      BIGINT       NOT NULL COMMENT '用户ID（逻辑外键 -> sys_user.id）',
    title        VARCHAR(100) NOT NULL COMMENT '消息标题',
    content      VARCHAR(500) NOT NULL COMMENT '消息内容',
    message_type VARCHAR(16)  NOT NULL COMMENT '消息类型：ORDER/COUPON/SYSTEM',
    biz_type     VARCHAR(32)  DEFAULT NULL COMMENT '业务类型，如 ORDER/COUPON',
    biz_id       VARCHAR(64)  DEFAULT NULL COMMENT '业务对象ID（订单号/优惠券ID等）',
    target_path  VARCHAR(255) DEFAULT NULL COMMENT '前端跳转路径，如 /portal/orders',
    is_read      TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否已读：1是 0否',
    read_at      DATETIME     DEFAULT NULL COMMENT '已读时间',
    created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by   BIGINT       DEFAULT NULL COMMENT '创建人',
    updated_by   BIGINT       DEFAULT NULL COMMENT '更新人',
    is_deleted   TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
    PRIMARY KEY (id),
    KEY idx_user_message_user_id (user_id),
    KEY idx_user_message_type (message_type),
    KEY idx_user_message_is_read (is_read)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='用户消息表';

-- ---------------------------------------------------------------------
-- 操作日志表（最小字段集，至少保留 created_at）
-- ---------------------------------------------------------------------
CREATE TABLE operation_log
(
    id         BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id    BIGINT      DEFAULT NULL COMMENT '操作人ID（逻辑外键 -> sys_user.id）',
    username   VARCHAR(50) DEFAULT NULL COMMENT '操作人账号',
    module     VARCHAR(50) DEFAULT NULL COMMENT '业务模块，如 PRODUCT/STOCK/ORDER/AGENT',
    action     VARCHAR(100) DEFAULT NULL COMMENT '操作动作',
    biz_id     VARCHAR(64) DEFAULT NULL COMMENT '业务对象ID（订单号/SKU ID/任务ID等）',
    detail     TEXT COMMENT '操作详情',
    ip         VARCHAR(64) DEFAULT NULL COMMENT '请求IP',
    created_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_operation_log_created_at (created_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='操作日志表';
