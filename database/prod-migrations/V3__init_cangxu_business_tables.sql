-- ============================================================================
-- 仓序（CangXu）核心业务表结构（全部采用 cx_ 前缀，InnoDB + utf8mb4_general_ci）
-- ============================================================================

-- 1. 商品分类
CREATE TABLE cx_category (
    id          BIGINT       NOT NULL COMMENT '分类ID',
    code        VARCHAR(64)  NOT NULL COMMENT '分类编码（唯一）',
    name        VARCHAR(128) NOT NULL COMMENT '分类名称',
    parent_id   BIGINT       NOT NULL DEFAULT 0 COMMENT '父分类ID',
    sort_order  INT          NOT NULL DEFAULT 0 COMMENT '排序',
    status      CHAR(1)      NOT NULL DEFAULT '0' COMMENT '状态（0正常 1停用）',
    remark      VARCHAR(500) NULL COMMENT '备注',
    create_by   BIGINT       NULL COMMENT '创建者',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by   BIGINT       NULL COMMENT '更新者',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_cx_category_code (code),
    KEY idx_cx_category_parent (parent_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='商品分类表';

-- 2. 商品 SPUB
CREATE TABLE cx_product (
    id          BIGINT       NOT NULL COMMENT '商品ID',
    code        VARCHAR(64)  NOT NULL COMMENT '商品编码（唯一）',
    name        VARCHAR(200) NOT NULL COMMENT '商品名称',
    category_id BIGINT       NOT NULL COMMENT '分类ID',
    brand       VARCHAR(100) NULL COMMENT '品牌',
    unit        VARCHAR(32)  NOT NULL DEFAULT '件' COMMENT '计量单位（首版整件）',
    status      CHAR(1)      NOT NULL DEFAULT '0' COMMENT '状态（0正常 1停用）',
    remark      VARCHAR(500) NULL COMMENT '备注',
    create_by   BIGINT       NULL COMMENT '创建者',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by   BIGINT       NULL COMMENT '更新者',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_cx_product_code (code),
    KEY idx_cx_product_category (category_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='商品SPU表';

-- 3. 商品 SKU
CREATE TABLE cx_sku (
    id             BIGINT         NOT NULL COMMENT 'SKU ID',
    product_id     BIGINT         NOT NULL COMMENT '所属商品ID',
    sku_code       VARCHAR(64)    NOT NULL COMMENT 'SKU编码（唯一）',
    sku_name       VARCHAR(200)   NOT NULL COMMENT 'SKU名称',
    spec_text      VARCHAR(255)   NULL COMMENT '规格描述',
    purchase_price DECIMAL(14, 2) NOT NULL DEFAULT 0.00 COMMENT '参考采购价（元，销售员不可见）',
    sale_price     DECIMAL(14, 2) NOT NULL DEFAULT 0.00 COMMENT '参考销售价（元）',
    safety_stock   INT            NOT NULL DEFAULT 0 COMMENT '安全库存阈值',
    status         CHAR(1)        NOT NULL DEFAULT '0' COMMENT '状态（0正常 1停用）',
    create_by      BIGINT         NULL COMMENT '创建者',
    create_time    DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by      BIGINT         NULL COMMENT '更新者',
    update_time    DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_cx_sku_code (sku_code),
    KEY idx_cx_sku_product (product_id),
    CONSTRAINT chk_cx_sku_prices CHECK (purchase_price >= 0 AND sale_price >= 0 AND safety_stock >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='商品SKU表';

-- 4. 仓库
CREATE TABLE cx_warehouse (
    id          BIGINT       NOT NULL COMMENT '仓库ID',
    code        VARCHAR(64)  NOT NULL COMMENT '仓库编码（唯一）',
    name        VARCHAR(128) NOT NULL COMMENT '仓库名称',
    address     VARCHAR(255) NULL COMMENT '仓库地址',
    contact     VARCHAR(64)  NULL COMMENT '联系人',
    phone       VARCHAR(32)  NULL COMMENT '联系电话',
    status      CHAR(1)      NOT NULL DEFAULT '0' COMMENT '状态（0正常 1停用）',
    remark      VARCHAR(500) NULL COMMENT '备注',
    create_by   BIGINT       NULL COMMENT '创建者',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by   BIGINT       NULL COMMENT '更新者',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_cx_warehouse_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='仓库表';

-- 5. 用户仓库授权
CREATE TABLE cx_user_warehouse (
    id           BIGINT   NOT NULL COMMENT '授权ID',
    user_id      BIGINT   NOT NULL COMMENT '用户ID',
    warehouse_id BIGINT   NOT NULL COMMENT '仓库ID',
    create_by    BIGINT   NULL COMMENT '创建者',
    create_time  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_warehouse (user_id, warehouse_id),
    KEY idx_uw_warehouse (warehouse_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='用户仓库授权表';

-- 6. 供应商
CREATE TABLE cx_supplier (
    id          BIGINT       NOT NULL COMMENT '供应商ID',
    code        VARCHAR(64)  NOT NULL COMMENT '供应商编码（唯一）',
    name        VARCHAR(200) NOT NULL COMMENT '供应商名称',
    contact     VARCHAR(64)  NULL COMMENT '联系人',
    phone       VARCHAR(32)  NULL COMMENT '联系电话',
    address     VARCHAR(255) NULL COMMENT '地址',
    status      CHAR(1)      NOT NULL DEFAULT '0' COMMENT '状态（0正常 1停用）',
    remark      VARCHAR(500) NULL COMMENT '备注',
    create_by   BIGINT       NULL COMMENT '创建者',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by   BIGINT       NULL COMMENT '更新者',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_cx_supplier_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='供应商表';

-- 7. 客户
CREATE TABLE cx_customer (
    id          BIGINT       NOT NULL COMMENT '客户ID',
    code        VARCHAR(64)  NOT NULL COMMENT '客户编码（唯一）',
    name        VARCHAR(200) NOT NULL COMMENT '客户名称',
    contact     VARCHAR(64)  NULL COMMENT '联系人',
    phone       VARCHAR(32)  NULL COMMENT '联系电话',
    address     VARCHAR(255) NULL COMMENT '地址',
    status      CHAR(1)      NOT NULL DEFAULT '0' COMMENT '状态（0正常 1停用）',
    remark      VARCHAR(500) NULL COMMENT '备注',
    create_by   BIGINT       NULL COMMENT '创建者',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by   BIGINT       NULL COMMENT '更新者',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_cx_customer_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='客户表';

-- 8. 采购订单
CREATE TABLE cx_purchase_order (
    id            BIGINT         NOT NULL COMMENT '采购订单ID',
    order_no      VARCHAR(64)    NOT NULL COMMENT '采购单号（唯一）',
    warehouse_id  BIGINT         NOT NULL COMMENT '入库仓库ID',
    supplier_id   BIGINT         NOT NULL COMMENT '供应商ID',
    supplier_name VARCHAR(200)   NOT NULL COMMENT '供应商名称快照',
    status        VARCHAR(32)    NOT NULL COMMENT '状态（DRAFT/PENDING_APPROVAL/PENDING_RECEIPT/COMPLETED/CANCELLED）',
    total_qty     INT            NOT NULL DEFAULT 0 COMMENT '总件数',
    total_amount  DECIMAL(14, 2) NOT NULL DEFAULT 0.00 COMMENT '总金额',
    remark        VARCHAR(500)   NULL COMMENT '备注',
    reject_reason VARCHAR(500)   NULL COMMENT '驳回原因',
    submit_by     BIGINT         NULL COMMENT '提交人',
    submit_time   DATETIME       NULL COMMENT '提交时间',
    approve_by    BIGINT         NULL COMMENT '审核人',
    approve_time  DATETIME       NULL COMMENT '审核时间',
    receive_by    BIGINT         NULL COMMENT '收货人',
    receive_time  DATETIME       NULL COMMENT '收货完成时间',
    cancel_by     BIGINT         NULL COMMENT '取消人',
    cancel_time   DATETIME       NULL COMMENT '取消时间',
    create_by     BIGINT         NULL COMMENT '创建者',
    create_time   DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by     BIGINT         NULL COMMENT '更新者',
    update_time   DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_cx_po_order_no (order_no),
    KEY idx_cx_po_wh_status (warehouse_id, status),
    KEY idx_cx_po_receive_time (receive_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='采购订单表';

-- 9. 采购订单明细
CREATE TABLE cx_purchase_item (
    id          BIGINT         NOT NULL COMMENT '明细ID',
    order_id    BIGINT         NOT NULL COMMENT '采购订单ID',
    line_no     INT            NOT NULL COMMENT '行号',
    sku_id      BIGINT         NOT NULL COMMENT 'SKU ID',
    sku_code    VARCHAR(64)    NOT NULL COMMENT 'SKU编码快照',
    sku_name    VARCHAR(200)   NOT NULL COMMENT 'SKU名称快照',
    spec_text   VARCHAR(255)   NULL COMMENT '规格快照',
    qty         INT            NOT NULL COMMENT '采购数量',
    unit_price  DECIMAL(14, 2) NOT NULL COMMENT '采购单价',
    line_amount DECIMAL(14, 2) NOT NULL COMMENT '行金额',
    PRIMARY KEY (id),
    UNIQUE KEY uk_cx_po_item_sku (order_id, sku_id),
    CONSTRAINT chk_cx_po_item_qty CHECK (qty > 0 AND unit_price >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='采购订单明细表';

-- 10. 采购入库单
CREATE TABLE cx_purchase_receipt (
    id                BIGINT         NOT NULL COMMENT '入库单ID',
    receipt_no        VARCHAR(64)    NOT NULL COMMENT '入库单号（唯一）',
    purchase_order_id BIGINT         NOT NULL COMMENT '来源采购订单ID（首版一单一张有效入库单）',
    purchase_order_no VARCHAR(64)    NOT NULL COMMENT '来源采购单号',
    warehouse_id      BIGINT         NOT NULL COMMENT '仓库ID',
    supplier_id       BIGINT         NOT NULL COMMENT '供应商ID',
    total_qty         INT            NOT NULL COMMENT '入库总件数',
    total_amount      DECIMAL(14, 2) NOT NULL COMMENT '入库总金额',
    operator_id       BIGINT         NOT NULL COMMENT '收货人ID',
    operator_name     VARCHAR(64)    NOT NULL COMMENT '收货人姓名',
    receive_time      DATETIME       NOT NULL COMMENT '收货时间',
    create_time       DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_cx_pr_receipt_no (receipt_no),
    UNIQUE KEY uk_cx_pr_po_id (purchase_order_id),
    KEY idx_cx_pr_wh_time (warehouse_id, receive_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='采购入库单表';

-- 11. 采购入库单明细
CREATE TABLE cx_purchase_receipt_item (
    id               BIGINT         NOT NULL COMMENT '入库明细ID',
    receipt_id       BIGINT         NOT NULL COMMENT '入库单ID',
    purchase_item_id BIGINT         NOT NULL COMMENT '来源采购明细ID',
    sku_id           BIGINT         NOT NULL COMMENT 'SKU ID',
    sku_code         VARCHAR(64)    NOT NULL COMMENT 'SKU编码快照',
    sku_name         VARCHAR(200)   NOT NULL COMMENT 'SKU名称快照',
    qty              INT            NOT NULL COMMENT '入库数量',
    unit_price       DECIMAL(14, 2) NOT NULL COMMENT '单价快照',
    line_amount      DECIMAL(14, 2) NOT NULL COMMENT '行金额',
    PRIMARY KEY (id),
    UNIQUE KEY uk_cx_pri_po_item (purchase_item_id),
    KEY idx_cx_pri_receipt (receipt_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='采购入库单明细表';

-- 12. 销售订单
CREATE TABLE cx_sales_order (
    id            BIGINT         NOT NULL COMMENT '销售订单ID',
    order_no      VARCHAR(64)    NOT NULL COMMENT '销售单号（唯一）',
    warehouse_id  BIGINT         NOT NULL COMMENT '发货仓库ID',
    customer_id   BIGINT         NOT NULL COMMENT '客户ID',
    customer_name VARCHAR(200)   NOT NULL COMMENT '客户名称快照',
    status        VARCHAR(32)    NOT NULL COMMENT '状态（DRAFT/PENDING_APPROVAL/PENDING_DELIVERY/COMPLETED/CANCELLED）',
    total_qty     INT            NOT NULL DEFAULT 0 COMMENT '总件数',
    total_amount  DECIMAL(14, 2) NOT NULL DEFAULT 0.00 COMMENT '总金额',
    remark        VARCHAR(500)   NULL COMMENT '备注',
    reject_reason VARCHAR(500)   NULL COMMENT '驳回原因',
    submit_by     BIGINT         NULL COMMENT '提交人',
    submit_time   DATETIME       NULL COMMENT '提交时间',
    approve_by    BIGINT         NULL COMMENT '审核人',
    approve_time  DATETIME       NULL COMMENT '审核时间',
    deliver_by    BIGINT         NULL COMMENT '发货人',
    deliver_time  DATETIME       NULL COMMENT '发货完成时间',
    cancel_by     BIGINT         NULL COMMENT '取消人',
    cancel_time   DATETIME       NULL COMMENT '取消时间',
    create_by     BIGINT         NULL COMMENT '创建者',
    create_time   DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by     BIGINT         NULL COMMENT '更新者',
    update_time   DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_cx_so_order_no (order_no),
    KEY idx_cx_so_wh_status (warehouse_id, status),
    KEY idx_cx_so_deliver_time (deliver_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='销售订单表';

-- 13. 销售订单明细
CREATE TABLE cx_sales_item (
    id          BIGINT         NOT NULL COMMENT '明细ID',
    order_id    BIGINT         NOT NULL COMMENT '销售订单ID',
    line_no     INT            NOT NULL COMMENT '行号',
    sku_id      BIGINT         NOT NULL COMMENT 'SKU ID',
    sku_code    VARCHAR(64)    NOT NULL COMMENT 'SKU编码快照',
    sku_name    VARCHAR(200)   NOT NULL COMMENT 'SKU名称快照',
    spec_text   VARCHAR(255)   NULL COMMENT '规格快照',
    qty         INT            NOT NULL COMMENT '销售数量',
    unit_price  DECIMAL(14, 2) NOT NULL COMMENT '销售单价',
    line_amount DECIMAL(14, 2) NOT NULL COMMENT '行金额',
    PRIMARY KEY (id),
    UNIQUE KEY uk_cx_so_item_sku (order_id, sku_id),
    CONSTRAINT chk_cx_so_item_qty CHECK (qty > 0 AND unit_price >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='销售订单明细表';

-- 14. 销售出库单
CREATE TABLE cx_sales_delivery (
    id             BIGINT         NOT NULL COMMENT '出库单ID',
    delivery_no    VARCHAR(64)    NOT NULL COMMENT '出库单号（唯一）',
    sales_order_id BIGINT         NOT NULL COMMENT '来源销售订单ID（首版一单一张有效出库单）',
    sales_order_no VARCHAR(64)    NOT NULL COMMENT '来源销售单号',
    warehouse_id   BIGINT         NOT NULL COMMENT '仓库ID',
    customer_id    BIGINT         NOT NULL COMMENT '客户ID',
    total_qty      INT            NOT NULL COMMENT '出库总件数',
    total_amount   DECIMAL(14, 2) NOT NULL COMMENT '出库总金额',
    operator_id    BIGINT         NOT NULL COMMENT '发货人ID',
    operator_name  VARCHAR(64)    NOT NULL COMMENT '发货人姓名',
    deliver_time   DATETIME       NOT NULL COMMENT '发货时间',
    create_time    DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_cx_sd_delivery_no (delivery_no),
    UNIQUE KEY uk_cx_sd_so_id (sales_order_id),
    KEY idx_cx_sd_wh_time (warehouse_id, deliver_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='销售出库单表';

-- 15. 销售出库单明细
CREATE TABLE cx_sales_delivery_item (
    id            BIGINT         NOT NULL COMMENT '出库明细ID',
    delivery_id   BIGINT         NOT NULL COMMENT '出库单ID',
    sales_item_id BIGINT         NOT NULL COMMENT '来源销售明细ID',
    sku_id        BIGINT         NOT NULL COMMENT 'SKU ID',
    sku_code      VARCHAR(64)    NOT NULL COMMENT 'SKU编码快照',
    sku_name      VARCHAR(200)   NOT NULL COMMENT 'SKU名称快照',
    qty           INT            NOT NULL COMMENT '出库数量',
    unit_price    DECIMAL(14, 2) NOT NULL COMMENT '单价快照',
    line_amount   DECIMAL(14, 2) NOT NULL COMMENT '行金额',
    PRIMARY KEY (id),
    UNIQUE KEY uk_cx_sdi_so_item (sales_item_id),
    KEY idx_cx_sdi_delivery (delivery_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='销售出库单明细表';

-- 16. 实时库存余额
CREATE TABLE cx_inventory (
    id              BIGINT   NOT NULL COMMENT '库存ID',
    warehouse_id    BIGINT   NOT NULL COMMENT '仓库ID',
    sku_id          BIGINT   NOT NULL COMMENT 'SKU ID',
    on_hand_qty     INT      NOT NULL DEFAULT 0 COMMENT '实物在库数量',
    reserved_qty    INT      NOT NULL DEFAULT 0 COMMENT '已预占数量',
    balance_version BIGINT   NOT NULL DEFAULT 0 COMMENT '单调递增余额版本号',
    update_time     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_cx_inv_wh_sku (warehouse_id, sku_id),
    KEY idx_cx_inv_sku (sku_id),
    CONSTRAINT chk_cx_inv_non_negative CHECK (on_hand_qty >= 0 AND reserved_qty >= 0 AND on_hand_qty >= reserved_qty)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='实时库存余额表';

-- 17. 库存预占明细
CREATE TABLE cx_stock_reservation (
    id             BIGINT      NOT NULL COMMENT '预占ID',
    inventory_id   BIGINT      NOT NULL COMMENT '库存ID',
    warehouse_id   BIGINT      NOT NULL COMMENT '仓库ID',
    sku_id         BIGINT      NOT NULL COMMENT 'SKU ID',
    sales_order_id BIGINT      NOT NULL COMMENT '销售订单ID',
    sales_item_id  BIGINT      NOT NULL COMMENT '销售明细ID（唯一）',
    reserved_qty   INT         NOT NULL COMMENT '预占数量',
    status         VARCHAR(16) NOT NULL COMMENT '状态（ACTIVE/RELEASED/CONSUMED）',
    create_time    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_cx_res_sales_item (sales_item_id),
    KEY idx_cx_res_order (sales_order_id),
    KEY idx_cx_res_inv_status (inventory_id, status),
    CONSTRAINT chk_cx_res_qty CHECK (reserved_qty > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='库存预占明细表';

-- 18. 库存变动流水（只追加，不可物理删除）
CREATE TABLE cx_stock_ledger (
    id                BIGINT      NOT NULL COMMENT '流水ID',
    inventory_id      BIGINT      NOT NULL COMMENT '库存ID',
    warehouse_id      BIGINT      NOT NULL COMMENT '仓库ID',
    sku_id            BIGINT      NOT NULL COMMENT 'SKU ID',
    balance_version   BIGINT      NOT NULL COMMENT '变动后余额版本号',
    action_type       VARCHAR(32) NOT NULL COMMENT '动作类型（PURCHASE_IN/SALES_RESERVE/SALES_RELEASE/SALES_OUT）',
    source_order_type VARCHAR(32) NOT NULL COMMENT '来源单据类型（PURCHASE_ORDER/SALES_ORDER）',
    source_order_id   BIGINT      NOT NULL COMMENT '来源订单ID',
    source_order_no   VARCHAR(64) NOT NULL COMMENT '来源订单号',
    source_doc_no     VARCHAR(64) NULL COMMENT '关联收发单号',
    source_line_id    BIGINT      NOT NULL COMMENT '来源单据明细ID',
    on_hand_before    INT         NOT NULL COMMENT '变动前实物在库',
    on_hand_delta     INT         NOT NULL COMMENT '实物增减量',
    on_hand_after     INT         NOT NULL COMMENT '变动后实物在库',
    reserved_before   INT         NOT NULL COMMENT '变动前已预占',
    reserved_delta    INT         NOT NULL COMMENT '预占增减量',
    reserved_after    INT         NOT NULL COMMENT '变动后已预占',
    operator_id       BIGINT      NOT NULL COMMENT '操作人ID',
    operator_name     VARCHAR(64) NOT NULL COMMENT '操作人姓名',
    request_key       VARCHAR(128) NULL COMMENT '请求幂等键',
    occurred_at       DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '业务发生时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_cx_ledger_inv_ver (inventory_id, balance_version),
    UNIQUE KEY uk_cx_ledger_source_action (source_order_type, source_line_id, action_type),
    KEY idx_cx_ledger_wh_sku_time (warehouse_id, sku_id, occurred_at),
    KEY idx_cx_ledger_source_order (source_order_type, source_order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='库存变动流水表';

-- 19. 业务幂等请求去重表
CREATE TABLE cx_idempotency (
    id            BIGINT       NOT NULL COMMENT '记录ID',
    operator_id   BIGINT       NOT NULL COMMENT '操作人ID',
    action        VARCHAR(64)  NOT NULL COMMENT '业务动作标识',
    request_key   VARCHAR(128) NOT NULL COMMENT '客户端请求键',
    request_hash  VARCHAR(64)  NOT NULL COMMENT '请求体SHA-256摘要',
    warehouse_id  BIGINT       NULL COMMENT '关联仓库ID（用于重试权限复核）',
    resource_type VARCHAR(32)  NULL COMMENT '结果资源类型',
    resource_id   BIGINT       NULL COMMENT '结果资源ID',
    response_json TEXT         NULL COMMENT '成功响应快照JSON',
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_cx_idem_op_action_key (operator_id, action, request_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='业务请求幂等去重表';
