# 仓序（CangXu）第二轮修复与本地验收报告

本报告记录对 Codex 第一轮独立审查问题的全部二轮修复、隔离验证、分级性能实测与剩余风险。

---

## 1. P0 修复明细与验证证据

### 1.1 P0.1 SKU 远程分页搜索

- **修改文件**：
  - [CxSkuMapper.java](../backend/cangxu-modules/cangxu-master/src/main/java/com/cangxu/master/mapper/CxSkuMapper.java)
  - [ProductService.java](../backend/cangxu-modules/cangxu-master/src/main/java/com/cangxu/master/service/ProductService.java)
  - [ProductController.java](../backend/cangxu-modules/cangxu-master/src/main/java/com/cangxu/master/controller/ProductController.java)
  - [master.ts](../frontend/src/api/cangxu/master.ts)
  - [purchase/order/index.vue](../frontend/src/views/cangxu/purchase/order/index.vue)
  - [sales/order/index.vue](../frontend/src/views/cangxu/sales/order/index.vue)
- **实现要点**：
  - 移除 `ProductService.searchSkus` 固定 `LIMIT 100`，改由 `CxSkuMapper.selectSkuPage` 关联 `cx_product` 按 `s.sku_code`、`s.sku_name`、`p.code`、`p.name` 分页检索（默认 `pageSize=20`，上限 `50`），并支持 `ids` 逗号分隔批量回显（`selectSkusByIds`）。
  - 采购与销售订单页改为 `<el-select filterable remote reserve-keyword>`，内置 `250ms` 防抖、`skuSearchSeq` 丢弃过时响应、`selectedSkuMap` 保留已选与编辑回显行、底部“加载更多”分页按钮。
- **验证命令与真实输出**：
  - `SecondRoundFixesIntegrationTest.testRemoteSkuSearchBeyond100AndOrderPersistence`：在真实 MySQL 8.4 插入 115 个合成 SKU（`R2-SKU-001`..`R2-SKU-115`，商品编码 `PRD-R2-BATCH`），按 SKU 编码查出第 `101` 与第 `115` 个（`total=1`）、按商品编码分页返回 `total=115` / `size=20`、按 `ids` 回显，并用第 `115` 个 SKU 成功创建并保存采购单。
  - Playwright `acceptance.mjs` 在新建采购单/销售单弹窗中通过 `.el-select` 输入关键字远程检索并选择 `SKU-KB-87-RED` 保存下单。
- **结论**：**通过**。

### 1.2 P0.2 角色权限、采购成本脱敏与轻量化选项

- **修改文件**：
  - [WarehouseScopeGuardImpl.java](../backend/cangxu-modules/cangxu-master/src/main/java/com/cangxu/master/security/WarehouseScopeGuardImpl.java)
  - [PurchaseOrderService.java](../backend/cangxu-modules/cangxu-purchase/src/main/java/com/cangxu/purchase/service/PurchaseOrderService.java)
  - [PartyOptionVo.java](../backend/cangxu-modules/cangxu-master/src/main/java/com/cangxu/master/domain/vo/PartyOptionVo.java)
  - [SupplierService.java](../backend/cangxu-modules/cangxu-master/src/main/java/com/cangxu/master/service/SupplierService.java)、[SupplierController.java](../backend/cangxu-modules/cangxu-master/src/main/java/com/cangxu/master/controller/SupplierController.java)
  - [CustomerService.java](../backend/cangxu-modules/cangxu-master/src/main/java/com/cangxu/master/service/CustomerService.java)、[CustomerController.java](../backend/cangxu-modules/cangxu-master/src/main/java/com/cangxu/master/controller/CustomerController.java)
  - [InventoryQueryController.java](../backend/cangxu-modules/cangxu-inventory/src/main/java/com/cangxu/inventory/controller/InventoryQueryController.java)
  - [purchase/order/index.vue](../frontend/src/views/cangxu/purchase/order/index.vue)、[purchase/receipt/index.vue](../frontend/src/views/cangxu/purchase/receipt/index.vue)、[product/index.vue](../frontend/src/views/cangxu/product/index.vue)
- **实现要点**：
  - `WarehouseScopeGuardImpl.isSalesCostHidden()` 改为白名单制：仅 `superadmin`、`admin`、`buyer`、`manager` 返回 `false`，仓管（`warehouse_keeper`）、销售（`sales`）及其他角色默认隐藏采购成本。
  - `PurchaseOrderService` 在订单分页/详情、入库单分页/详情、收货返回及 `cx_idempotency` 幂等重放分支全部执行 `maskReceiptCost` / `hideCost` 脱敏，确保 `totalAmount`、`unitPrice`、`lineAmount` 返回 `null`。
  - `suppliers/options` 与 `customers/options` 仅返回 `PartyOptionVo(id, code, name)` 并分别限定 `@SaCheckPermission`；`/cangxu/skus` 与 `/cangxu/inventory/stocks/by-product/{productId}` 同步收紧 `@SaCheckPermission`。
  - 采购/销售订单页 `onMounted` 不再预拉 `options` 与全量 SKU，确保仓管打开页面收发货不触发 `403`，前端同步隐藏成本金额列。
- **验证命令与真实输出**：
  - `SecondRoundFixesIntegrationTest.testCostMaskingAndLightweightOptionsAcrossRoles`：实测 `keeper_hd` 调用 `options` 返回 `403`、`buyer01` 调用 `options` 仅含 `{id, code, name}`、`keeper_hd` 收货与幂等重放返回中 `totalAmount`/`unitPrice`/`lineAmount` 均为 `null`、`keeper_hn` 跨仓返回 `4031`。
  - Playwright `acceptance.mjs` 验证 `keeper_hd` 打开采购单页面不出现 `总金额` 列且无报错。
- **导出功能说明**：**未执行（无导出入口）** — 当前系统未提供 Excel/CSV 导出接口。
- **结论**：**通过**（导出项无入口）。

### 1.3 P0.3 干净构建、生产空库安全与容器编排

- **修改/新增文件**：
  - `../database/prod-migrations/`（`V1`、`V2`、`V3`、`V5`、`V6`，剔除 `admin`/`test`/`test1`/`buyer01..manager01` 硬编码口令与演示主数据，不改 `database/migrations/` 已有校验和）
  - [ProdAdminBootstrapRunner.java](../backend/ruoyi-admin/src/main/java/org/dromara/web/runner/ProdAdminBootstrapRunner.java)
  - [pom.xml](../backend/ruoyi-admin/pom.xml)、[application.yml](../backend/ruoyi-admin/src/main/resources/application.yml)、[application-prod.yml](../backend/ruoyi-admin/src/main/resources/application-prod.yml)
  - [login.vue](../frontend/src/views/login.vue)、[.env.production](../frontend/.env.production)
  - [backend.Dockerfile](../deploy/backend.Dockerfile)、[frontend.Dockerfile](../deploy/frontend.Dockerfile)、[docker-compose.yml](../deploy/docker-compose.yml)、[.env.prod.example](../deploy/.env.prod.example)
- **验证与真实输出**：
  - `docker compose -f deploy/docker-compose.yml --env-file deploy/.env.prod.example config -q`：退出码 `0`。
  - 从无 `.toolchain`、`target`、`node_modules`、`dist` 的干净源码副本构建：
    - `pnpm install --frozen-lockfile`（含 `pnpm-workspace.yaml` 与 `esbuild: 0.28.1` override）`CLEAN_FE_INSTALL=0`，`pnpm run build:prod` `CLEAN_FE_BUILD=0`。
    - `mvn -pl ruoyi-admin -am package -DskipTests -q` `CLEAN_BE_BUILD=0`。
  - `prod` 生产空库实测（`cangxu_r2_prod`）：首启 `PROD_BOOT1_READY=True`，`sys_user` 仅含 `cxadmin`、`wh_cnt=0`、`sku_cnt=0`、`PROD_ADMIN_LOGIN_CODE=200`；重启后 `PROD_RESTART_READY=True`、`PROD_RESTART_LOGIN_CODE=200`。
- **未执行项及原因**：
  - `docker compose -f deploy/docker-compose.yml up -d --build` **未完成容器镜像 build**：因当前主机网络直连 `auth.docker.io:443` 超时（`dial tcp 104.244.46.21:443: connectex`），无法拉取 `maven:3.9.9-eclipse-temurin-21`、`node:24-alpine`、`nginx:1.27-alpine` 基础镜像。

### 1.4 P0.4 Git 忽略、`.dockerignore` 与文档相对链接

- **修改/新增文件**：[.gitignore](../.gitignore)、[.dockerignore](../.dockerignore)、[README.md](../README.md)、[api-docs.md](api-docs.md)、[migration-and-recovery.md](migration-and-recovery.md)。
- **验证**：`git status --short` 确认 `**/node_modules/`、`**/target/`、`**/logs/`、`deploy/.env` 及内部交接文档均已排除，原有用户文件均保留在磁盘未删除。

---

## 2. P1 验证与性能优化证据

### 2.1 P1.1 集成测试双轮全跑与加强版 Playwright E2E

- **集成测试两轮全跑**：在隔离库 `cangxu_r2_test`（`127.0.0.1:24306`）连续完整执行 5 个测试类（16 个用例 × 2 轮）：
  - 第 1 轮：`R2_JUNIT_ROUND1_EXIT=0`（`BUILD SUCCESS`，0 失败、0 错误）
  - 第 2 轮：`R2_JUNIT_ROUND2_EXIT=0`（`BUILD SUCCESS`，0 失败、0 错误）
- **Playwright E2E（[acceptance.mjs](../tests/e2e/acceptance.mjs)）**：按真实捕获单号（`PO-...`、`SO-...`）、仓库与 SKU 定位，精准断言 `onHand=100, reserved=80, available=20` → C 单拦截含 `可用库存不足`/`SKU-KB-87-RED`/`缺 10` 且仍 `待审核` → 发货/取消后 `onHand=70, reserved=0, available=70`、`keeper_hd` 无采购金额列、`keeper_hn` 跨仓隔离，输出 `E2E_ACCEPTANCE_PASSED`。重启后端后 `E2E_RESTART_STOCK=onHand:70,reserved:0,available:70`，对账 `balanced:True, rows:1, queries:7`。

### 2.2 P1.2 一致快照分批对账

- **修改文件**：[InventoryReconcileService.java](../backend/cangxu-modules/cangxu-inventory/src/main/java/com/cangxu/inventory/service/InventoryReconcileService.java)、[CxStockReservationMapper.java](../backend/cangxu-modules/cangxu-inventory/src/main/java/com/cangxu/inventory/mapper/CxStockReservationMapper.java)、[ReconcileReportVo.java](../backend/cangxu-modules/cangxu-inventory/src/main/java/com/cangxu/inventory/domain/vo/ReconcileReportVo.java)。
- **实测结果**：
  - 单元测试注入孤立预占与预占不匹配异常均准确检出且不自动改库。
  - 压测后对 `100,004` 行库存与 `1,000,164` 条流水执行全量对账：`balanced:True, rows:100004, discrepancyRows:0, queries:807, elapsedMs:8261`。

### 2.3 P1.3 SQL 聚合看板与真实 `EXPLAIN`

- **修改/新增文件**：[DashboardQueryMapper.java](../backend/cangxu-modules/cangxu-dashboard/src/main/java/com/cangxu/dashboard/mapper/DashboardQueryMapper.java)、[DashboardService.java](../backend/cangxu-modules/cangxu-dashboard/src/main/java/com/cangxu/dashboard/service/DashboardService.java)、[CxInventoryMapper.java](../backend/cangxu-modules/cangxu-inventory/src/main/java/com/cangxu/inventory/mapper/CxInventoryMapper.java)、[InventoryQueryService.java](../backend/cangxu-modules/cangxu-inventory/src/main/java/com/cangxu/inventory/service/InventoryQueryService.java)、[V6__add_query_indexes.sql](../database/migrations/V6__add_query_indexes.sql)。
- **真实 `EXPLAIN` 原文**：见 [perf-r2/explain-r2.txt](perf-r2/explain-r2.txt)。
  - `queryLedgers ORDER BY id DESC LIMIT 20`：命中 `PRIMARY`，`Backward index scan`，`rows=40`。
  - `queryLedgers COUNT(*)`：命中覆盖索引 `idx_cx_ledger_wh_id`（`Using index`）。
  - `Dashboard sumSalesDaily` / `countSalesTodos`：分别命中 `idx_cx_sd_wh_time`、`idx_cx_so_wh_status`（`Using index`）。
  - **仍存在的问题**：`queryStocks` 按 `update_time DESC, id ASC` 排序在选定 `uk_cx_inv_wh_sku` 时出现 `Using temporary; Using filesort`；`Dashboard countLowStock` / `selectTopLowStocks` 因跨表计算 `(i.on_hand_qty - i.reserved_qty) < s.safety_stock` 仍需扫描 `cx_sku`（约 `9.69` 万行）。

### 2.4 P1.4 分级 k6 压测（目标与实测分列）

原始脱敏 JSON 汇总见：[perf-r2/k6-small-summary.json](perf-r2/k6-small-summary.json)、[perf-r2/k6-r2-10vu.json](perf-r2/k6-r2-10vu.json)、[perf-r2/k6-r2-25vu.json](perf-r2/k6-r2-25vu.json)、[perf-r2/k6-r2-50vu.json](perf-r2/k6-r2-50vu.json)、[perf-r2/k6-r2-100vu.json](perf-r2/k6-r2-100vu.json)。

| 场景 / 档位 | 目标（方案第 9 节） | 读 avg / p95 | 写 avg / p95 | 业务成功 / 4092 / 4093 | 连接失败 / 其他错误 | 热点库存与对账 |
|---|---|---|---|---|---|---|
| 小数据基线（10 VU, 100 SKU） | 正确性基准 | `100.99ms` / `150ms` | `209ms` / `628.52ms` | `40` / `19` / `1` | `0` / `0` | `200/200/0`, 负库存 `0`, `balanced=true` |
| 百万基线 `10 VU` (Pool 1) | 读 P95<300ms, 写<500ms, 0失败 | `520.96ms` / `1.18s` | `101.71ms` / `414.5ms` | `40` / `159` / `1` | `0` / `0` | `200/200/0`, `PENDING_DELIVERY=40`, `PENDING_APPROVAL=160` |
| 百万基线 `25 VU` (Pool 2) | 同上 | `996.3ms` / `2.56s` | `192.13ms` / `473.61ms` | `40` / `134` / `26` | `0` / `0` | `200/200/0`, `PENDING_DELIVERY=40`, `PENDING_APPROVAL=160` |
| 百万基线 `50 VU` (Pool 3) | 同上 | `1.85s` / `4.14s` | `308.98ms` / `574.39ms` | `40` / `103` / `57` | `0` / `0` | `200/200/0`, `PENDING_DELIVERY=40`, `PENDING_APPROVAL=160` |
| 百万基线 `100 VU` (Pool 4) | 同上 | `3.22s` / `5.87s` | `623.86ms` / `865.62ms` | `40` / `57` / `103` | `0` / `0` | `200/200/0`, `PENDING_DELIVERY=40`, `PENDING_APPROVAL=160` |

- **关键结论**：
  - 经过 P1.3 看板 SQL 聚合与 `V6` 索引优化，以及 k6 分级脚本收敛后，**全部 4 档（`10/25/50/100 VU`）传输与系统错误率均降至 `0.00%`（`connect_failed=0, other_errors=0`）**，全过程无超卖、无负库存，压测后全量 10 万库存批量对账 `balanced=true`（`8.26s`、`807` 次查询）。
  - **SLA 未达标项**：10 万库存 + 100 万流水规模下，因 `countLowStock`/`selectTopLowStocks` 跨表计算缺口及百万行 `COUNT(*)` 实时开销，读接口在 10~100 VU 下 P95（`1.18s`~`5.87s`）与 50/100 VU 写接口 P95（`574.39ms`/`865.62ms`）高于 `<300ms`/`<500ms` 目标。

---

## 3. 剩余风险与后续建议

1. **Docker 生产镜像尚未在本机实构建**：需在具备 Docker Hub / 私有镜像源访问能力的环境中执行一次 `docker compose -f deploy/docker-compose.yml up -d --build` 完成镜像构建与端到端容器化联调。
2. **10 万级读接口 SLA 仍高于 300ms 目标**：若生产库达到 10 万+ SKU，建议为经营看板增加短期缓存或物化低库存表，并将库存/流水列表切换为延迟关联或游标分页以消除大表 `COUNT(*)` 与跨表排序开销。
