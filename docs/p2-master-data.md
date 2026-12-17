# 仓序（CangXu）P2 主数据与仓库权限验证报告

> 日期：2026-12-17 | 状态：P2 全部通过

## 1. 已交付内容

- **数据库迁移（`database/migrations/`）**：
  - `V3__init_cangxu_business_tables.sql`：创建 19 张 `cx_*` 业务表，含全部编码唯一索引、单据防重约束、`cx_inventory` 非负约束（`on_hand_qty >= reserved_qty >= 0`）、流水版本号唯一约束及幂等表 `cx_idempotency`。
  - `V4__init_cangxu_demo_master_data.sql`：初始化华东仓 `WH-HD`、华南仓 `WH-HN`、仓库授权（`keeper_hd` 仅限华东仓、`keeper_hn` 仅限华南仓）、4 个数码分类、4 个商品与 5 个 SKU（含 `SKU-KB-87-RED`，期初库存为 0）、2 家供应商与 2 家客户。
- **后端 `cangxu-master` 模块（`com.cangxu.master.*`）**：
  - `WarehouseScopeGuardImpl`：基于 Sa-Token 登录态与 `cx_user_warehouse` 强制校验仓库访问权限；对纯销售角色隐藏采购成本。
  - `CategoryController`、`ProductController`（含 `/cangxu/skus`）、`WarehouseController`、`UserWarehouseController`、`SupplierController`、`CustomerController`：遵循 `R<PageResult<T>>` / `R<T>` 标准响应，支持编码唯一校验、停用保留历史、操作审计日志。
- **前端页面（`frontend/src/views/cangxu/`）**：
  - 实现 `category`、`product`（含多规格 SKU 动态编辑、详情抽屉及采购价角色隔离）、`warehouse`、`warehouse-auth`、`supplier`、`customer` 共 6 个页面与 `api/cangxu/master.ts`。

## 2. 实测验证结果

| 验证项 | 实测结果 |
|---|---|
| Flyway `V3`、`V4` 迁移（dev & test） | `cangxu_dev` 与 `cangxu_test` 的 `flyway_schema_history` 均显示 4 条 `success=1`，二次启动幂等 |
| 跨仓权限：`admin` | `/cangxu/warehouses` 返回 `WH-HD, WH-HN` |
| 跨仓权限：`keeper_hn`（仅华南仓） | 列表仅返回 `WH-HN`；请求 `WH-HD` 详情返回 `code=4031`（无权访问该仓库数据） |
| 跨仓权限：`keeper_hd`（仅华东仓） | 列表仅返回 `WH-HD`；请求 `WH-HN` 详情返回 `code=4031`（无权访问该仓库数据） |
| 采购成本脱敏：`sales01` vs `buyer01` | `sales01` 查询 `SKU-KB-87-RED` 返回 `purchasePrice=null, salePrice=429.00`；`buyer01` 返回 `purchasePrice=299.00` |
| 唯一编码校验 | 重复新增 `WH-HD` 被拒绝（`code=500`） |
| 前后端构建 | 后端 32 模块 `BUILD SUCCESS`；前端 `pnpm run build:prod` 退出码 `0` |
