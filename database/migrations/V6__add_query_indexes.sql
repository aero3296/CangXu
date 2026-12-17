-- V6: 二轮修复 - 流水按 id 倒序分页、库存按仓库更新时间排序索引（V3 已含收发单时间索引）
CREATE INDEX idx_cx_ledger_wh_id ON cx_stock_ledger (warehouse_id, id DESC);
CREATE INDEX idx_cx_inv_wh_upd_id ON cx_inventory (warehouse_id, update_time DESC, id ASC);
