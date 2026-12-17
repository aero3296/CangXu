# 仓序（CangXu）接口文档说明

完整 OpenAPI 3.1 规范已从运行实例导出至：[openapi-cangxu.json](openapi-cangxu.json)（共 `45` 个业务路径）。本地启动后端后亦可在线访问 `http://127.0.0.1:18080/doc.html`（Knife4j）或 `/v3/api-docs/1.%E4%BB%93%E5%BA%8F%E4%B8%9A%E5%8A%A1%E6%8E%A5%E5%8F%A3`。

## 1. 通用请求头与认证约定

- **登录接口**：`POST /auth/login`
  - 请求体：`{"clientId":"e5cd7e4891bf95d1d19206ce24a7b32e","grantType":"password","username":"<账号>","password":"<密码>"}`
- **认证请求头**：
  - `Authorization: Bearer <access_token>`
  - `clientid: e5cd7e4891bf95d1d19206ce24a7b32e`
- **强幂等写接口请求头**：
  - `X-Idempotency-Key: <唯一请求键>`（采购收货、销售审核预占、销售发货、销售取消、驳回等状态跃迁接口强制要求）

## 2. 业务错误码约定

| 错误码 | 含义 | 典型触发场景 |
|---|---|---|
| `200` | 操作成功 | 正常返回或幂等重放缓存结果 |
| `403` | 无菜单/接口权限 | Sa-Token `@SaCheckPermission` 拦截未授权角色 |
| `4001` | 请求参数或幂等键缺失/冲突 | 缺少 `X-Idempotency-Key` 或同一幂等键请求体摘要不一致 |
| `4031` | 无目标仓库数据权限 | 跨仓操作（如 `keeper_hn` 访问华东中心仓 `WH-HD`） |
| `4091` | 单据状态冲突 | 对已取消/已完成单据重复提交、审核、收货或发货 |
| `4092` | 可用库存不足 | 销售审核预占时 `available_qty < demand_qty`，返回具体 SKU 与缺口 |
| `4093` | 并发锁冲突 | 极端并发抢占下 `DeadlockRetryHelper` 达到有界重试上限后保护性返回 |

## 3. 核心业务接口分组（`/cangxu/**`）

- **主数据管理**：
  - `/cangxu/categories`（商品分类 CRUD）
  - `/cangxu/products`、`/cangxu/products/{id}`（商品与 SKU CRUD，仅 `superadmin`/`admin`/`buyer`/`manager` 可见 `purchasePrice`，其余角色返回 `null`）
  - `GET /cangxu/skus`（远程分页搜索 SKU，支持 `keyword` 匹配 SKU 编码/名称及商品编码/名称、`status`、`pageNum`、`pageSize`（上限 50）、`ids` 逗号分隔回显，返回 `PageResult<SkuVo>`；权限：`cx:product:list` / `cx:purchase:add` / `cx:purchase:edit` / `cx:sales:add` / `cx:sales:edit`）
  - `/cangxu/warehouses`、`/cangxu/warehouse-auth`（仓库与用户仓权分配）
  - `/cangxu/suppliers`、`GET /cangxu/suppliers/options`（轻量下拉仅返回 `id`、`code`、`name`，权限：`cx:supplier:list` / `cx:purchase:add` / `cx:purchase:edit`）
  - `/cangxu/customers`、`GET /cangxu/customers/options`（轻量下拉仅返回 `id`、`code`、`name`，权限：`cx:customer:list` / `cx:sales:add` / `cx:sales:edit`）
- **采购闭环**：
  - `/cangxu/purchase-orders`（CRUD、`submit`、`approve`、`reject`、`receive`、`cancel`；非白名单角色自动将 `totalAmount`、`unitPrice`、`lineAmount` 脱敏为 `null`，含幂等重放）
  - `/cangxu/purchase-receipts`（采购入库单列表与详情，同上按角色脱敏采购成本）
- **销售闭环**：
  - `/cangxu/sales-orders`（CRUD、`submit`、`approve`、`reject`、`deliver`、`cancel`）
  - `/cangxu/sales-deliveries`（销售出库单列表与详情）
- **库存与对账**：
  - `/cangxu/inventory/stocks`（实时库存余量分页查询，含 `onHandQty`、`reservedQty`、`availableQty`，`lowStockOnly=true` 在数据库侧过滤保证分页总数准确）
  - `/cangxu/inventory/stocks/by-product/{productId}`（按商品查询分仓库存，权限：`cx:inventory:list` / `cx:product:query`）
  - `/cangxu/inventory/reservations`（销售预占明细查询）
  - `/cangxu/inventory/ledgers`（不可变库存流水查询，按 `id DESC` 分页）
  - `/cangxu/inventory/reconcile`、`POST /cangxu/inventory/reconcile/run`（`REPEATABLE_READ` 一致快照下按 500 行/批只读对账，返回 `queryCount`）
- **经营看板**：
  - `GET /cangxu/dashboard/overview`（SQL 分组聚合与数据库侧 Top 20，非白名单角色隐藏采购入库金额）
