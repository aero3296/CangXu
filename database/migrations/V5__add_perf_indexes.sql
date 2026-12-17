-- V5: 仓序高频分页排序与流水查询覆盖索引优化
CREATE INDEX idx_cx_ledger_wh_sku_ver ON cx_stock_ledger (warehouse_id, sku_id, balance_version DESC);
CREATE INDEX idx_cx_so_wh_status_time ON cx_sales_order (warehouse_id, status, create_time DESC);
CREATE INDEX idx_cx_po_wh_status_time ON cx_purchase_order (warehouse_id, status, create_time DESC);
