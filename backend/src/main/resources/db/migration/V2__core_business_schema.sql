-- =====================================================================
-- ECops 切片2：电商核心与异常发现
-- V2__core_business_schema.sql
-- 内容：订单、订单明细、库存、库存流水、异常记录、物流轨迹
-- 约定：逻辑外键不建物理外键；金额 decimal(12,2)；时间 datetime；
--       布尔 tinyint(1) 且 is_ 前缀；每表统一审计字段。
-- 注意：order 为 MySQL 保留字，DDL 与后续 SQL 均需使用反引号。
-- =====================================================================

-- ---------------------------------------------------------------------
-- 订单表
-- ---------------------------------------------------------------------
CREATE TABLE `order`
(
    id           BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    order_no     VARCHAR(32)    NOT NULL COMMENT '订单号',
    user_id      BIGINT         NOT NULL COMMENT '下单用户ID（逻辑外键 -> sys_user.id）',
    total_amount DECIMAL(12, 2) NOT NULL DEFAULT 0.00 COMMENT '订单总金额',
    status       TINYINT        NOT NULL DEFAULT 10 COMMENT '订单状态：10待支付 20已支付待发货 30已发货 40已完成 50已取消 60异常',
    paid_at      DATETIME       DEFAULT NULL COMMENT '支付时间',
    receiver_name    VARCHAR(50)  DEFAULT NULL COMMENT '收货人姓名（E4 判定）',
    receiver_phone   VARCHAR(20)  DEFAULT NULL COMMENT '收货人手机号（E4 判定）',
    receiver_address VARCHAR(255) DEFAULT NULL COMMENT '收货地址（E4 判定）',
    created_at   DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at   DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by   BIGINT         DEFAULT NULL COMMENT '创建人',
    updated_by   BIGINT         DEFAULT NULL COMMENT '更新人',
    is_deleted   TINYINT(1)     NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
    PRIMARY KEY (id),
    UNIQUE KEY idx_order_no (order_no),
    KEY idx_user_id (user_id),
    KEY idx_status (status)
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
    sku_id      BIGINT         NOT NULL COMMENT '商品SKU ID',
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
    sku_id        BIGINT     NOT NULL COMMENT '商品SKU ID',
    available_qty INT        NOT NULL DEFAULT 0 COMMENT '可用库存',
    locked_qty    INT        NOT NULL DEFAULT 0 COMMENT '预占库存',
    version       INT        NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    created_at    DATETIME   NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at    DATETIME   NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by    BIGINT     DEFAULT NULL COMMENT '创建人',
    updated_by    BIGINT     DEFAULT NULL COMMENT '更新人',
    is_deleted    TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
    PRIMARY KEY (id),
    UNIQUE KEY uk_sku_id (sku_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='库存表';

-- ---------------------------------------------------------------------
-- 库存流水表
-- ---------------------------------------------------------------------
CREATE TABLE stock_flow
(
    id         BIGINT     NOT NULL AUTO_INCREMENT COMMENT '主键',
    sku_id     BIGINT     NOT NULL COMMENT '商品SKU ID',
    order_no   VARCHAR(32) NOT NULL COMMENT '订单号',
    biz_type   VARCHAR(16) NOT NULL COMMENT '业务类型：LOCK-预占 DEDUCT-扣减 RELEASE-释放',
    change_qty INT        NOT NULL COMMENT '本段变更数量',
    before_qty INT        NOT NULL COMMENT '变更前可用库存',
    after_qty  INT        NOT NULL COMMENT '变更后可用库存',
    created_at DATETIME   NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME   NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by BIGINT     DEFAULT NULL COMMENT '创建人',
    updated_by BIGINT     DEFAULT NULL COMMENT '更新人',
    is_deleted TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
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
    order_no     VARCHAR(32) NOT NULL COMMENT '订单号',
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
    order_no      VARCHAR(32) NOT NULL COMMENT '订单号',
    status        VARCHAR(32) NOT NULL COMMENT '物流状态，如 运输中',
    last_track_at DATETIME    DEFAULT NULL COMMENT '最新轨迹时间',
    created_at    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by    BIGINT      DEFAULT NULL COMMENT '创建人',
    updated_by    BIGINT      DEFAULT NULL COMMENT '更新人',
    is_deleted    TINYINT(1)  NOT NULL DEFAULT 0 COMMENT '是否删除：1是 0否',
    PRIMARY KEY (id),
    UNIQUE KEY idx_order_no (order_no)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='物流轨迹表';

-- ---------------------------------------------------------------------
-- 商品SKU表（极简）：下单时按 skuId 取单价
-- 按人类确认的最小字段集，仅保留 created_at。
-- ---------------------------------------------------------------------
CREATE TABLE sku
(
    id         BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键（即 skuId）',
    sku_name   VARCHAR(100)   NOT NULL COMMENT '商品名称',
    price      DECIMAL(12, 2) NOT NULL COMMENT '商品单价',
    created_at DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='商品SKU表';

-- ---------------------------------------------------------------------
-- 支付流水表（E1 判定数据来源）
-- 按人类确认的最小字段集，仅保留 created_at。
-- ---------------------------------------------------------------------
CREATE TABLE payment_record
(
    id         BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    order_no   VARCHAR(32)    NOT NULL COMMENT '订单号',
    pay_no     VARCHAR(64)    NOT NULL COMMENT '支付流水号',
    status     VARCHAR(16)    NOT NULL COMMENT '支付状态：SUCCESS/FAIL',
    amount     DECIMAL(12, 2) NOT NULL COMMENT '支付金额',
    created_at DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_order_no (order_no)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='支付流水表';

-- ---------------------------------------------------------------------
-- 退款记录表（E5 判定数据来源）
-- 按人类确认的最小字段集，仅保留 created_at。
-- ---------------------------------------------------------------------
CREATE TABLE refund_record
(
    id         BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    order_no   VARCHAR(32)    NOT NULL COMMENT '订单号',
    refund_no  VARCHAR(64)    NOT NULL COMMENT '退款流水号',
    status     VARCHAR(16)    NOT NULL COMMENT '退款状态：SUCCESS/FAIL',
    amount     DECIMAL(12, 2) NOT NULL COMMENT '退款金额',
    created_at DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_order_no (order_no)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='退款记录表';
