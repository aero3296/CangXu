# 仓序（CangXu）P5 工作台与独立库存对账验证报告

> 日期：2026-12-17 | 状态：P5 全部通过

## 1. 已交付内容

- **独立只读库存对账引擎（`cangxu-inventory`）**：
  - `InventoryReconcileService`（`@Transactional(readOnly = true)`）：逐行校验余额非负与 `onHand >= reserved`、汇总校验 `ACTIVE` 预占明细、按 `balance_version ASC` 重放全部 `cx_stock_ledger` 核对版本连续性与前后衔接及终值一致、检查孤立 `ACTIVE` 预占；发现异常仅输出定位信息，绝不自动改库。
  - 接口：`GET /cangxu/inventory/reconcile`、`POST /cangxu/inventory/reconcile/run`。
- **只读工作台统计模块（`cangxu-dashboard`）**：
  - `DashboardService` & `DashboardController`（`GET /cangxu/dashboard/overview`）：按授权仓库与时间范围统计采购入库金额（对纯销售角色置 `null`）、销售出库金额、库存件数、低库存预警、待办计数及最近待办列表、每日收发趋势。
- **前端工作台与对账页（`frontend/src/views/`）**：
  - `cangxu/dashboard/index.vue`（KPI 卡片、ECharts 收发趋势图、待办快捷入口、低库存预警表）、`cangxu/inventory/reconcile/index.vue`（只读对账与差异定位表），并替换默认首页 `views/index.vue`。

## 2. 真实 MySQL 8.4 集成测试结果

运行命令：`mvn.cmd -s .toolchain/maven-settings.xml -pl ruoyi-admin -am test -Dtest=PurchaseAndInventoryIntegrationTest,SalesConcurrencyIntegrationTest,DashboardAndReconcileIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false`

- **结果**：`Tests run: 10, Failures: 0, Errors: 0, Skipped: 0`（`BUILD SUCCESS`）。
  1. `testDashboardRoleIsolationAndReconcileBalanced`：华东/华南双仓收发取消后对账 `balanced=true, discrepancyRows=0`；工作台采购/销售金额与收发单快照精确一致；`keeper_hn` 仅见华南仓 40 件且跨仓请求华东仓报 `4031`；`sales01` `purchaseInAmount=null` 且 `purchaseTrendAmounts=null`。
  2. `testReconcileDetectsTamperingWithoutAutoModifyingDb`：模拟 SQL 篡改 `on_hand_qty=99` 后，对账准确检出 `LEDGER_REPLAY_MISMATCH` 并定位至具体仓库与 SKU，且数据库仍保持 99 未被自动修改。
- **前端构建**：`pnpm.cmd run build:prod` 退出码 `0`。
