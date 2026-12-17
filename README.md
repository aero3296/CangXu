# 仓序 CangXu · 多仓进销存

仓序面向有多个仓库的中小型经销商。采购到货后增加在库量，销售审核时预占可用库存，取消时释放预占，发货时同时扣减在库量和预占量。每笔库存变化都能追溯到来源单据。

**Java 21 · Spring Boot 4.1.2 · MySQL 8.4 · Redis 7.4 · Vue 3 · TypeScript · Element Plus**

[观看 30 秒演示](previews/v1/walkthrough.webm) · [业务架构](docs/architecture.md) · [数据库设计](docs/er-diagram.md) · [接口文档](docs/api-docs.md) · [本地启动](#本地启动)

![经营工作台，展示多仓收发金额、库存、待办与预警](previews/v1/overview.png)

## 一张待审核销售单为什么缺货？

以下截图来自独立的 90 天模拟数据集，包含 3 个仓库、113 个 SKU、300 张采购单、1,000 张销售单与 2,223 条库存流水。普通开发库只初始化基础资料。

1. 从工作台进入[销售待审核](previews/v1/pending.png)，打开 `SO-D90-20261217-1000`。华东中心仓需要 74 件商品，可用 64 件，缺 10 件。
2. 从[订单明细](previews/v1/order.png)点击「查库存」，核对[仓库余额](previews/v1/stock.png)。点击 SKU 编码查看[库存流水](previews/v1/ledger.png)，再点单号回到[来源订单](previews/v1/source.png)。
3. 查看[库存对账](previews/v1/balanced.png)。275 条余额与流水重放、有效预占全部吻合。缺货意味着可用量不足，账实仍可以一致。

![销售订单明细中的可用库存与缺货提示](previews/v1/order.png)

## 库存一致性

| 场景 | 实现 |
| --- | --- |
| 多人同时审核 | 按 SKU 顺序加库存行锁，事务内校验可用量。数据库约束要求在库量 ≥ 预占量 ≥ 0。 |
| 收货、审核、取消或出库遇到重复请求 | 对采购收货和销售的三个操作，先锁订单再查幂等记录。同一操作人、动作与请求键命中时，校验请求摘要和仓库权限后回放结果。重试需复用原 `X-Idempotency-Key`。 |
| 对账与追溯 | 每次变动记录数量差、前后余额、版本和来源。只读对账在一致性快照下检查余额、预占和流水。 |
| 跨仓访问与成本 | 仓管员只能访问授权仓库。后端对销售、仓管等角色隐藏采购成本，前端同步隐藏对应字段。 |

## 本地启动

准备 JDK 21、Maven 3.9+、Node.js 22.12+ 或 24、pnpm 10 和 Docker Compose。以下命令均从仓库根目录执行。请使用独立开发环境，默认配置仅用于本机。

启动 MySQL 开发库（13306）、测试库（23306）和 Redis（16379）。等待容器健康后运行集成测试并打包。**测试会改写测试数据**，请先确认 `CANGXU_TEST_DB_*` 指向专用测试库。

```sh
docker compose -f deploy/docker-compose.dev.yml up -d
docker compose -f deploy/docker-compose.dev.yml ps
mvn -f backend/pom.xml -pl ruoyi-admin -am package "-Dtest=*IntegrationTest" "-Dsurefire.failIfNoSpecifiedTests=false" "-DskipTests=false"
```

在一个终端启动后端。Windows 重新打包前请先关闭占用同名 JAR 的旧实例。

```sh
java -jar backend/ruoyi-admin/target/ruoyi-admin.jar --spring.profiles.active=dev --server.address=127.0.0.1 --server.port=18080
```

在另一终端启动前端，再打开 [本地工作台](http://127.0.0.1:18081)。

```sh
pnpm --dir frontend install --frozen-lockfile
pnpm --dir frontend run dev
```

开发环境可使用 `manager01` 查看全仓数据，使用 `keeper_hn` 验证华南仓可见范围。开发账号初始化见 [开发库初始化脚本](database/migrations/V2__init_cangxu_rbac_and_menus.sql)。请勿将开发配置用于公网服务。

## 验收与部署

从初始库存为零的商品开始，依次收货 100 件、审核两张销售单（30 件和 50 件）。此时只剩 20 件可用，再审核 30 件应提示缺 10 件。发出第一单并取消第二单后，预期在库 70 件、预占 0 件、可用 70 件。最后运行库存对账。

- 业务集成测试在 [六个测试类](backend/ruoyi-admin/src/test/java/com/cangxu/) 中，覆盖采购、销售并发、权限、幂等、故障回滚、工作台和对账。另有 [端到端测试](tests/e2e/) 和 [压测脚本](tests/perf/)。[历史验收报告](docs/r3-acceptance.md) 中的压测数字对应当时的环境和版本。
- [模拟数据脚本](scripts/seed_demo_90d.py) 仅供一次性隔离演示库使用。先完成开发迁移，确认没有业务单据，再显式指定容器、数据库与截止日期。脚本会开启 MySQL 全局 `local_infile`，完成后应恢复原值。
- [开发迁移](database/migrations/) 包含演示账号。[生产迁移](database/prod-migrations/) 使用独立空库。部署前按 [生产配置模板](deploy/.env.prod.example) 在本机配置 `deploy/.env`，设置独立数据库、Redis、JWT 和初始管理员凭据。参见[部署编排](deploy/docker-compose.yml)与[迁移恢复说明](docs/migration-and-recovery.md)。
- 可选接口加密默认关闭。启用时需自行配置后端 `CANGXU_API_PUBLIC_KEY`、`CANGXU_API_PRIVATE_KEY` 与前端对应参数。浏览器中的值可被访问，不能用来保管服务端秘密。

## 代码与许可

[仓序业务模块](backend/cangxu-modules/) 实现商品、采购、销售、库存与工作台，[业务页面](frontend/src/views/cangxu/) 和 [API 封装](frontend/src/api/cangxu/) 对应前端实现。认证、权限框架和通用组件复用 RuoYi-Vue-Plus 与 plus-ui。

保留上游 [后端许可](backend/LICENSE)、[前端许可](frontend/LICENSE) 和 [第三方声明](THIRD_PARTY_NOTICES.md)。仓序新增代码尚未单独指定开源许可证。

