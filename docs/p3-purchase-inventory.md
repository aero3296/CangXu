# 仓序（CangXu）P3 采购订单与库存账本验证报告

> 日期：2026-12-17 | 状态：P3 全部通过

## 1. 已交付内容

- **幂等与并发控制（`cangxu-core`）**：
  - `CxIdempotency`、`CxIdempotencyMapper`、`IdempotencyHelper`（SHA-256 摘要校验、锁内回放、权限复核、同事务成功快照）。
  - `DeadlockRetryHelper`（MySQL 锁冲突/死锁有界重试，最多 5 次，随机退避 15～55ms）。
  - `OrderNoGenerator`（`PO-`、`PR-`、`SO-`、`SD-` 唯一单号）。
- **唯一库存与流水账本（`cangxu-inventory`）**：
  - `InventoryCommandService.applyPurchaseReceipt`：`Propagation.MANDATORY` 同事务执行，按 `skuId ASC` 统一顺序加锁；`insertIgnoreZero` + `selectForUpdate` + `increaseOnHand`（校验 `balance_version` 与影响行数 == 1）+ `cx_stock_ledger`（`PURCHASE_IN`）。
  - `InventoryQueryService` & `InventoryQueryController`（`/cangxu/inventory/stocks`、`/by-product/{id}`、`/ledgers`）：全部强制按授权仓库过滤。
- **采购业务（`cangxu-purchase`）**：
  - `PurchaseOrderService`、`PurchaseOrderController`、 `PurchaseReceiptController`：草稿建单/编辑（服务端重算金额、单据内 SKU 不重复、保存名称快照）、提交、审核（不增库存）、驳回、取消、整单收货（幂等 + 死锁重试 + 同事务入库）。
- **前端页面（`frontend/src/views/cangxu/`）**：
  - 实现 `purchase/order`、`purchase/receipt`、`inventory/stock`、`inventory/ledger`，并在商品详情抽屉中增加分仓库存展示。

## 2. 真实 MySQL 8.4 集成测试结果（`PurchaseAndInventoryIntegrationTest`）

运行命令：`mvn.cmd -s .toolchain/maven-settings.xml -pl ruoyi-admin -am test -Dtest=PurchaseAndInventoryIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false`

- **结果**：`Tests run: 3, Failures: 0, Errors: 0, Skipped: 0`（`BUILD SUCCESS`）。
  1. `testFullPurchaseFlowAndConcurrentIdempotency`：审核不增库存；20 线程同 `requestKey` 并发收货仅产生 1 张入库单与 1 条流水，在库 100、版本 1；更换 `requestKey` 再次收货被 `4091` 拒绝；同 `requestKey` 更换订单被 `4094` 拒绝。
  2. `testConcurrentFirstInboundSameWarehouseAndSku`：两个不同采购单同时首次向 `(WH-HN, SKU-KB-87-TEA)` 并发入库，真实触发 InnoDB `Deadlock found` 后由 `DeadlockRetryHelper` 自动退避 31ms 重试成功，最终仅 1 条余额记录（在库 100、版本 2），流水版本 `1 → 2` 且 `onHandBefore/After` 严格连续衔接。
  3. `testCrossWarehouseAccessDenied`：`keeper_hn` 访问华东仓采购订单与库存均抛出 `4031` 越权拒绝。
- **前端构建**：`pnpm.cmd run build:prod` 退出码 `0`。
