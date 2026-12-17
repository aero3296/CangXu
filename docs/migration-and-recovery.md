# 仓序（CangXu）数据库迁移、备份恢复与演示数据说明

## 1. Flyway 迁移目录与版本清单

- **开发/测试目录**：`../database/migrations/`（`classpath:db/migration`，供 `dev` / `test` 环境使用）
- **生产空库目录**：`../database/prod-migrations/`（`classpath:db/prod-migration`，供 `prod` 环境使用，**不包含任何固定口令、演示账号或演示主数据**）

| 版本 | 开发迁移（`migrations/`） | 生产迁移（`prod-migrations/`） | 说明 |
|---|---|---|---|
| V1 | [V1__init_ry_system.sql](../database/migrations/V1__init_ry_system.sql) | [V1__init_ry_system.sql](../database/prod-migrations/V1__init_ry_system.sql) | 系统基础表；生产版移除 `admin`/`test`/`test1` 硬编码账号 |
| V2 | [V2__init_cangxu_rbac_and_menus.sql](../database/migrations/V2__init_cangxu_rbac_and_menus.sql) | [V2__init_cangxu_rbac_and_menus.sql](../database/prod-migrations/V2__init_cangxu_rbac_and_menus.sql) | 仓序菜单与 4 个业务角色；生产版移除 `buyer01..manager01` 演示账号 |
| V3 | [V3__init_cangxu_business_tables.sql](../database/migrations/V3__init_cangxu_business_tables.sql) | [V3__init_cangxu_business_tables.sql](../database/prod-migrations/V3__init_cangxu_business_tables.sql) | 19 张 `cx_*` 核心业务表与唯一/检查约束 |
| V4 | [V4__init_cangxu_demo_master_data.sql](../database/migrations/V4__init_cangxu_demo_master_data.sql) | *（生产环境跳过）* | 演示主数据与初始授权（期初库存为 0） |
| V5 | [V5__add_perf_indexes.sql](../database/migrations/V5__add_perf_indexes.sql) | [V5__add_perf_indexes.sql](../database/prod-migrations/V5__add_perf_indexes.sql) | 流水版本分页与订单状态时间分页索引 |
| V6 | [V6__add_query_indexes.sql](../database/migrations/V6__add_query_indexes.sql) | [V6__add_query_indexes.sql](../database/prod-migrations/V6__add_query_indexes.sql) | 流水按 `id DESC` 与库存按 `(warehouse_id, update_time DESC, id ASC)` 排序索引 |

## 2. 生产空库初始管理员引导

当以 `--spring.profiles.active=prod` 启动空库时，`ProdAdminBootstrapRunner` 会检查 `sys_user_role` 是否已存在超级管理员绑定：
- 若尚无绑定，则读取环境变量 `CANGXU_INIT_ADMIN_USERNAME`（默认 `admin`）与必填 `CANGXU_INIT_ADMIN_PASSWORD`（**不少于 12 位**，否则拒绝启动），使用 BCrypt 加密写入唯一初始管理员；
- 后续重启检测到已存在超级管理员绑定时自动幂等跳过。

## 3. 开发演示账号与主数据（仅 `dev` / `test`）

所有内置演示账号统一初始密码：`CangXu@2026`。

| 账号 | 角色 | 仓库权限 | 说明 |
|---|---|---|---|
| `buyer01` | 采购专员 (`buyer`) | `WH-HD`、`WH-HN` | 创建/提交采购单，可见采购成本 |
| `sales01` | 销售专员 (`sales`) | `WH-HD`、`WH-HN` | 创建/提交销售单，采购成本字段脱敏为 `null` |
| `keeper_hd` | 华东仓管员 (`warehouse_keeper`) | 仅 `WH-HD` | 华东仓收货、发货、查库存，采购成本字段脱敏为 `null` |
| `keeper_hn` | 华南仓管员 (`warehouse_keeper`) | 仅 `WH-HN` | 跨仓访问 `WH-HD` 返回 `4031`，采购成本字段脱敏为 `null` |
| `manager01` | 经营负责人 (`manager`) | 全部授权仓库 | 审核采购/销售单、只读对账、经营工作台，可见采购成本 |

## 4. MySQL 8.4 备份与恢复

```powershell
# 逻辑备份（开发库 cangxu_dev 示例）
docker exec cangxu-mysql-dev mysqldump -uroot -pcangxu_dev_root --single-transaction --routines --triggers cangxu_dev > E:\Dev\Projects\CangXu\cangxu_dev_backup.sql

# 恢复到空库
docker exec -i cangxu-mysql-dev mysql -uroot -pcangxu_dev_root cangxu_dev < E:\Dev\Projects\CangXu\cangxu_dev_backup.sql
```

## 5. 独立只读对账与故障排查

- 界面入口：**库存 -> 库存对账 -> 执行独立对账**（接口 `POST /cangxu/inventory/reconcile/run`）。
- `InventoryReconcileService` 在 `REPEATABLE_READ` 事务隔离级别下按 `cx_inventory.id` 每批 500 行分批读取并批量核对 SKU、有效预占和流水重放，绝不自动改库，仅输出精确定位差异及本轮 `queryCount`。
