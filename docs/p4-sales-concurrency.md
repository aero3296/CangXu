# 仓序（CangXu）P4 销售预占、取消与出库并发验证报告

> 日期：2026-12-17 | 状态：P4 全部通过

## 1. 已交付内容

- **库存原子命令扩展（`cangxu-inventory`）**：
  - `InventoryCommandService.reserveForSalesOrder`：按 `skuId ASC` 统一加锁，收集全部可用库存不足的 SKU 并给出准确短缺明细（`4092`）整单回滚；充足时原子增加 `reserved_qty`、写入 `cx_stock_reservation(ACTIVE)` 与 `SALES_RESERVE` 流水。
  - `InventoryCommandService.releaseSalesReservation`：条件更新 `ACTIVE -> RELEASED`、原子扣减 `reserved_qty`、写入 `SALES_RELEASE` 流水。
  - `InventoryCommandService.deliverForSalesOrder`：条件更新 `ACTIVE -> CONSUMED`、原子双扣减 `on_hand_qty` 与 `reserved_qty`、写入 `SALES_OUT` 流水。
  - `InventoryQueryController` 新增 `GET /cangxu/inventory/reservations`（按授权仓库过滤查询预占明细）。
- **销售业务模块（`cangxu-sales`）**：
  - `SalesOrderService`、`SalesOrderController`、`SalesDeliveryController`：草稿建单/编辑、提交、驳回、幂等审核预占（`SALES_APPROVE`）、幂等取消释放（`SALES_CANCEL`）、幂等整单发货（`SALES_DELIVER`），均由 `DeadlockRetryHelper` + `TransactionTemplate` + `WarehouseScopeGuard` 保护。
- **前端页面（`frontend/src/views/cangxu/`）**：
  - 实现 `sales/order/index.vue`、`sales/delivery/index.vue`，并在 `inventory/stock/index.vue` 增加预占明细抽屉。

## 2. 真实 MySQL 8.4 并发与主链路测试结果

运行命令：`mvn.cmd -s .toolchain/maven-settings.xml -pl ruoyi-admin -am test -Dtest=PurchaseAndInventoryIntegrationTest,SalesConcurrencyIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false`

- **结果**：`Tests run: 8, Failures: 0, Errors: 0, Skipped: 0`（`BUILD SUCCESS`）。
  1. `testSection1AcceptanceMainFlow`（方案第 1 节全链路）：采购 100 → 重复入库幂等仍 100 → 销售 A 审核 30（100/30/70）→ 销售 B 审核 50（100/80/20）→ 销售 C 审核 30 报 `4092` 缺 10 且保持 `PENDING_APPROVAL` → A 发货（70/50/20）→ B 取消（70/0/70）；`keeper_hn` 访问华东仓销售单报 `4031`。
  2. `test100ConcurrentApprovalsCompeteFor10Stock`（100 虚拟线程并发抢 10 件）：恰好 10 单成功、90 单报 `4092`，最终在库 10、预占 10、可用 0。
  3. `testConcurrentDeliveriesAfterReservations`（初始 100 已预占 20 和 30 并发出库）：`SALES_OUT` 流水严格连续（100→80→50 或 100→70→50），最终在库 50、预占 0。
  4. `testConcurrentCancelAndDeliverSameOrder`（同一销售单并发取消与发货）：恰好 1 个成功、1 个被状态机拒绝，库存与预占与终态一致。
  5. `testMultiSkuReverseOrderAndRollbackOnShortage`：多 SKU 任一行缺货整单回滚不留预占；相反顺序多 SKU 订单并发审核与出库无死锁失败（触发锁冲突时由 `DeadlockRetryHelper` 自动重试恢复）。
- **前端构建**：`pnpm.cmd run build:prod` 退出码 `0`。
