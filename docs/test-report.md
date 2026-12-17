# 仓序（CangXu）V1.0 测试与验收报告

> **二轮补充说明**：第一轮审查后已完成 P0/P1 修复与独立隔离复测，完整二轮修复明细、分级 k6 数据与真实 SQL `EXPLAIN` 见 [r2-fix-report.md](r2-fix-report.md)。

## 1. 测试环境与工具链

| 项目 | 实际规格与版本 |
|---|---|
| 操作系统 | Microsoft Windows 11 Home China |
| 处理器 | 12th Gen Intel(R) Core(TM) i5-12500H |
| 物理内存 | 15.8 GB |
| Java 运行时 | Temurin JDK 21.0.13.1+2-LTS |
| 构建工具 | Apache Maven 3.9.9 / pnpm 10.34.5 / Node.js v24.18.0 |
| 数据库 | MySQL 8.4（二轮独立验收容器 `cangxu-r2-mysql` `24306`） |
| 缓存与令牌存储 | Redis 7.4（二轮独立验收容器 `cangxu-r2-redis` `26379`） |
| 端到端测试 | Playwright 1.66.0 + Google Chrome + FFmpeg 8.0.1 |
| 性能压测工具 | Grafana k6 v0.55.0 |

---

## 2. 二轮核心验收矩阵

| 序号 | 测试项 | 二轮结论 | 核心证据与说明 |
|---|---|---|---|
| 1 | 完整 JUnit 集成测试双轮连跑（5 类 16 用例 × 2 轮） | **通过** | `PurchaseAndInventoryIntegrationTest`、`SalesConcurrencyIntegrationTest`、`DashboardAndReconcileIntegrationTest`、`SecurityFaultAndIdempotencyIntegrationTest`、`SecondRoundFixesIntegrationTest` 两轮均 `BUILD SUCCESS`（0 失败/0 错误） |
| 2 | 101+ SKU 远程分页搜索与角色成本脱敏 | **通过** | 115 个合成 SKU 第 101/115 个可查可保存；仓管/销售在采购单、入库单、收货及幂等重放中成本均为 `null`；`options` 仅返 `id/code/name` |
| 3 | 干净源码副本构建与 `prod` 空库启停 | **部分通过（Docker 镜像 build 未执行）** | 干净副本 `pnpm install --frozen-lockfile` + `build:prod` + `mvn package` 全部退出码 `0`；`prod` 空库仅初始化 `cxadmin`、零演示主数据、重启幂等；`docker compose build` 因外网连接 `auth.docker.io:443` 超时未执行 |
| 4 | 重构版 Playwright E2E 与重启持久化 | **通过** | [acceptance.mjs](../tests/e2e/acceptance.mjs) 按实际单号与 SKU 精准断言 `100/80/20 -> 70/0/70`、C 单缺 10、仓管无成本列、`keeper_hn` 隔离；重启后 `70/0/70`、`balanced=true` |
| 5 | `REPEATABLE_READ` 批量快照对账 | **通过** | 正常与注入异常均准确检测；100,004 行库存 + 1,000,164 条流水全量对账 `balanced=true, discrepancyRows=0, queries=807, elapsedMs=8261` |
| 6 | 分级 k6 压测（`10/25/50/100 VU`） | **稳定性与正确性通过；百万基线延迟 SLA 未达标** | 4 档均 `connect_failed=0, other_errors=0, http_req_failed=0.00%`，精准 `40` 成交 / `0` 超卖 / `0` 负库存；100 VU 下读 P95 `5.87s`、写 P95 `865.62ms` 高于 `<300ms`/`<500ms` 目标 |

---

## 3. 交付证据文件索引（相对路径）

- 二轮修复与分级压测明细：[r2-fix-report.md](r2-fix-report.md)
- 真实 `EXPLAIN` 原文：[perf-r2/explain-r2.txt](perf-r2/explain-r2.txt)
- 分级 k6 原始汇总：[perf-r2/k6-small-summary.json](perf-r2/k6-small-summary.json)、[perf-r2/k6-r2-10vu.json](perf-r2/k6-r2-10vu.json)、[perf-r2/k6-r2-25vu.json](perf-r2/k6-r2-25vu.json)、[perf-r2/k6-r2-50vu.json](perf-r2/k6-r2-50vu.json)、[perf-r2/k6-r2-100vu.json](perf-r2/k6-r2-100vu.json)
- OpenAPI 3.1 导出：[openapi-cangxu.json](openapi-cangxu.json)
- 验收截图与视频：[../previews/screenshots/](../previews/screenshots/) / [../previews/cangxu-demo.mp4](../previews/cangxu-demo.mp4)
