# 仓序（CangXu）第三轮收尾与本地验收报告

- **T0（开始时间）**：`2026-12-17 15:36:14`
- **结束时间**：`2026-12-17 16:17:15`（总耗时 `41m 01s`，未触发 90 分钟停开发/100 分钟硬上限）
- **终止原因**：全部第三轮计划任务与验证执行完毕，隔离资源已清理，原有环境保持完好。
- **隔离目标（已清理）**：
  - 容器：`cangxu-r3-mysql`（`127.0.0.1:25306`）、`cangxu-r3-redis`（`127.0.0.1:27379`）
  - 数据库：`cangxu_r3_test`、`cangxu_r3_e2e`、`cangxu_r3_demo90`、`cangxu_r3_perf`
  - 临时目录：`E:\Dev\Temp\CangXu-r3-run1`
- **原有环境未受影响确认**：`cangxu-mysql-dev`（`13306`）、`cangxu-mysql-test`（`23306`）、`cangxu-redis`（`16379`）保持 healthy；既有 18080 开发后端进程（PID `27812`）未中断；`V1`–`V6` 迁移校验和、`docs/r2-fix-report.md`、`docs/perf-r2/` 均未改动。

## 拟改文件基线 SHA-256（前 16 位）

- `FD2E4C7375D921C2` `frontend/src/views/cangxu/purchase/order/index.vue`
- `D452A3CA0EB246F3` `frontend/src/views/cangxu/sales/order/index.vue`
- `77AF2AC2CEDBEDE8` `frontend/src/views/cangxu/inventory/stock/index.vue`
- `EB4DC775EAAEFCD4` `frontend/src/views/cangxu/inventory/ledger/index.vue`
- `3A270756D04E9881` `frontend/src/views/login.vue`
- `4BF894EF16D65BFA` `frontend/src/router/index.ts`
- `3CC1039CAE70D686` `frontend/vite.config.ts`
- `761D8418E8BC08C7` `frontend/src/api/cangxu/inventory.ts`
- `F0A48C998CC7A229` `backend/.../InventoryQueryService.java`
- `4648F2A48D4BA0CD` `backend/.../InventoryQueryController.java`
- `26FA28B6D69F907B` `backend/.../IdempotencyHelper.java`
- `1397B37E437BC04F` `backend/.../CxIdempotencyMapper.java`

## 验收明细表

| 验收项 | 结论 | 核心改动文件 | 实际验证命令与结果 | 残留风险或阻断 |
|---|---|---|---|---|
| **A. 工作台待办直达业务单据** | 通过 | `frontend/src/views/cangxu/dashboard/index.vue`<br>`frontend/src/views/cangxu/purchase/order/index.vue`<br>`frontend/src/views/cangxu/sales/order/index.vue` | `ThirdRoundAcceptanceIntegrationTest`（`18/18` 通过）；Playwright `tests/e2e/r3-acceptance.mjs` 点击“采购待审核”跳转筛选列表、点击待办单号弹出详情抽屉（`r3-dashboard.png`、`r3-todo-detail.png`、`R3_E2E_EXIT=0`） | 无 |
| **B. 单据-库存-流水双向追溯** | 通过 | `frontend/src/views/cangxu/inventory/ledger/index.vue`<br>`frontend/src/views/cangxu/inventory/stock/index.vue`<br>`frontend/src/views/cangxu/purchase/order/index.vue`<br>`frontend/src/views/cangxu/sales/order/index.vue` | Playwright 验证详情抽屉“查库存”跳转、库存页 SKU 点击穿透流水、流水关联单据抽屉与中文预占状态标签（`r3-stock-tags.png`、`r3-ledger-trace.png`） | 无 |
| **C. 销售实时可用库存与 101+ SKU 回显** | 通过 | `backend/.../StockAvailableSummaryVo.java`<br>`backend/.../InventoryQueryService.java`<br>`backend/.../InventoryQueryController.java`<br>`frontend/src/api/cangxu/inventory.ts`<br>`frontend/src/views/cangxu/sales/order/index.vue`<br>`backend/.../ThirdRoundAcceptanceIntegrationTest.java` | `ThirdRoundAcceptanceIntegrationTest` 覆盖 70 可用/0 可用/4031 跨仓拒绝及 101 不同 SKU 订单全量回显；Playwright 验证 `sales01` 实时可用与缺货提示（`r3-sales-stock-preview.png`）及 101 SKU 末行编码 `R3-*-SKU-101` 完整回显（`r3-101-sku-edit.png`） | 无 |
| **D. 侧边栏/登录页精简与中文标签** | 通过 | `database/migrations/V7__ui_menu_cleanup.sql`<br>`database/prod-migrations/V7__ui_menu_cleanup.sql`<br>`frontend/src/router/index.ts`<br>`frontend/src/views/login.vue`<br>`frontend/src/views/cangxu/inventory/stock/index.vue` | Playwright 验证 `1366x768` 与 `800x900` 窄屏登录表单优先（`r3-login-desktop.png`、`r3-login-narrow.png`）、侧边栏仅 1 个“经营工作台”、`admin` 昵称 `陈管理员`、`/dashboard` 兼容直达、中文预占标签（`已预占`） | 无 |
| **E. 独立 90 天多仓演示数据生成器** | 通过 | `scripts/seed_demo_90d.py`<br>`README.md` | 隔离库 `cangxu_r3_demo90` 首次执行 exit `0`（`wh=3 skus=113 po=300 so=1000 ledgers=2223`），二次执行安全中止 exit `2`，`neg_rows=0`，`POST /cangxu/inventory/reconcile/run` 返回 `balanced=true, discrepancyRows=0` | 本脚本为 113 SKU（13 基础 + 100 扩展），如需 200+ SKU 可调整脚本内置生成数量 |
| **全量编译与后端 6 类集成回归** | 通过 | `frontend/vite.config.ts`<br>上述前后端文件 | 前端 `pnpm.cmd run build:prod` exit `0`（14s）；后端 6 类 18 个 JUnit 用例全部通过（`Tests run: 18, Failures: 0, Errors: 0, Skipped: 0`, exit `0`） | 因本地 18080 既有进程（PID `27812`）占用 `target/ruoyi-admin.jar` 文件锁，未强制杀进程覆盖 fat jar，隔离运行采用编译后 `target/classes` + `cp.argfile` 启动 |
| **Docker 干净构建检查** | 阻断（配置校验通过） | `deploy/docker-compose.yml`<br>`deploy/.env.prod.example` | `docker manifest inspect eclipse-temurin:21-jre-alpine` 20s 超时（`DOCKER_MANIFEST_TIMEOUT=20s`）；`docker compose -f deploy/docker-compose.yml --env-file deploy/.env.prod.example config -q` exit `0` | 本地缺少 `eclipse-temurin:21-jre-alpine`、`node:24-alpine`、`nginx:1.27-alpine` 基础镜像且外网 Docker Hub 不可达 |
| **单一瓶颈性能专项（`cx_idempotency` 无锁化）** | 通过 | `backend/.../CxIdempotencyMapper.java`<br>`backend/.../IdempotencyHelper.java`<br>`docs/perf-r3/k6-before.json`<br>`docs/perf-r3/k6-after.json` | 10 VU 同规模对比（`SKUs=100, HotPool=1x60, 15s read + 60 write iters`）：写请求 P95 从 `1003.06ms` 降至 `342.57ms`（**-65.8%**），Max 从 `1.11s` 降至 `406.42ms`，`200=40, 4092=20, 4093=0, other=0`，前后对账均 `balanced=true`；改后 `SecurityFaultAndIdempotencyIntegrationTest` + `SalesConcurrencyIntegrationTest` `8/8` 通过 | 本专项为 100 SKU / 10 VU 缩小数据集可控对比，非百万级全量压测 |

## 冻结建议

- **结论**：**同意冻结仓序（CangXu）V1.0 功能范围**，可交付 Codex 进行独立复核。
- **唯一非功能性环境阻断**：Docker 干净构建因本地缺少基础镜像且外网拉取超时未在离线环境完成镜像打包与容器启动；建议在具备镜像源或内网仓库的环境中执行 `docker compose -f deploy/docker-compose.yml --env-file deploy/.env.prod.example up -d --build` 完成最终容器化验真。
