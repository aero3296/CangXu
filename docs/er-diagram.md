# 仓序（CangXu）数据库 ER 图与约束说明

业务表全部以 `cx_` 为前缀，由 Flyway [V3__init_cangxu_business_tables.sql](../database/migrations/V3__init_cangxu_business_tables.sql) 创建，并在 [V5__add_perf_indexes.sql](../database/migrations/V5__add_perf_indexes.sql) 中补充高频排序覆盖索引。

```mermaid
erDiagram
    cx_category ||--o{ cx_product : "category_id"
    cx_product ||--o{ cx_sku : "product_id"
    cx_warehouse ||--o{ cx_user_warehouse : "warehouse_id"
    cx_warehouse ||--o{ cx_inventory : "warehouse_id"
    cx_sku ||--o{ cx_inventory : "sku_id"
    cx_inventory ||--o{ cx_stock_ledger : "inventory_id"
    cx_warehouse ||--o{ cx_purchase_order : "warehouse_id"
    cx_supplier ||--o{ cx_purchase_order : "supplier_id"
    cx_purchase_order ||--o{ cx_purchase_item : "order_id"
    cx_purchase_order ||--o| cx_purchase_receipt : "order_id"
    cx_purchase_receipt ||--o{ cx_purchase_receipt_item : "receipt_id"
    cx_warehouse ||--o{ cx_sales_order : "warehouse_id"
    cx_customer ||--o{ cx_sales_order : "customer_id"
    cx_sales_order ||--o{ cx_sales_item : "order_id"
    cx_sales_order ||--o{ cx_stock_reservation : "order_id"
    cx_sales_order ||--o| cx_sales_delivery : "order_id"
    cx_sales_delivery ||--o{ cx_sales_delivery_item : "delivery_id"

    cx_inventory {
        bigint id PK
        bigint warehouse_id
        bigint sku_id
        int on_hand_qty "CHECK >= 0"
        int reserved_qty "CHECK >= 0 AND <= on_hand_qty"
        bigint balance_version
    }

    cx_stock_ledger {
        bigint id PK
        bigint inventory_id
        bigint balance_version "UNIQUE(inventory_id, balance_version)"
        varchar action_type "PURCHASE_IN/SALES_RESERVE/SALES_RELEASE/SALES_OUT"
        varchar source_order_type
        bigint source_line_id "UNIQUE(source_order_type, source_line_id, action_type)"
        int on_hand_delta
        int reserved_delta
    }

    cx_stock_reservation {
        bigint id PK
        bigint order_id
        bigint order_item_id "UNIQUE(order_item_id)"
        bigint warehouse_id
        bigint sku_id
        int qty
        varchar status "ACTIVE/RELEASED/CONSUMED"
    }

    cx_idempotency {
        bigint id PK
        varchar biz_scope
        varchar idempotency_key "UNIQUE(biz_scope, idempotency_key)"
        varchar request_hash
        varchar status
    }
```

## 核心不变量约束

1. **数据库底线约束**：`cx_inventory` 强制 `on_hand_qty >= 0`、`reserved_qty >= 0` 与 `reserved_qty <= on_hand_qty`，且 `(warehouse_id, sku_id)` 全局唯一。
2. **流水不可变与防重**：`cx_stock_ledger` 通过 `uk_cx_ledger_inv_ver (inventory_id, balance_version)` 与 `uk_cx_ledger_source_action (source_order_type, source_line_id, action_type)` 保证单笔行项动作不会重复记账且版本号严格单调递增。
3. **单据编号唯一性**：仓库/SKU/供应商/客户编码及采购单/入库单/销售单/出库单单号均设有数据库唯一索引。
