# 仓序（CangXu）系统架构与核心机制

## 1. 模块化单体分层架构

```mermaid
flowchart TD
    UI["前端 Vue 3 + TypeScript + Element Plus (frontend/)"] -->|"HTTP + Sa-Token + X-Idempotency-Key"| Gateway["Spring Boot 4.1.2 / Jetty (ruoyi-admin)"]
    Gateway --> Auth["认证与权限底座 (ruoyi-common-satoken / ruoyi-system)"]
    Gateway --> Master["cangxu-master (主数据与仓库权限/成本脱敏)"]
    Gateway --> Purchase["cangxu-purchase (采购单与入库单)"]
    Gateway --> Sales["cangxu-sales (销售单与出库单)"]
    Gateway --> Dashboard["cangxu-dashboard (经营工作台聚合)"]
    Purchase --> Inv["cangxu-inventory (库存引擎 / 预占 / 流水 / 只读对账)"]
    Sales --> Inv
    Purchase --> Core["cangxu-core (幂等表 / 死锁重试 / 单号生成)"]
    Sales --> Core
    Inv --> Core
    Master --> DB[("MySQL 8.4 (cx_* 业务表 + Flyway V1~V5)")]
    Inv --> DB
    Core --> DB
    Auth --> Redis[("Redis 7.4 (Sa-Token 会话缓存)")]
```

## 2. 上游框架与原创业务边界

- **上游复用（MIT，详见 [THIRD_PARTY_NOTICES.md](../THIRD_PARTY_NOTICES.md)）**：`RuoYi-Vue-Plus v6.1.0`（认证、Sa-Token、RBAC、操作日志、MyBatis-Plus 基础设施）与 `plus-ui`（后台布局、路由、Axios 封装与组件库）。
- **原创仓序业务模块（`backend/cangxu-modules/`）**：`cangxu-core`、`cangxu-master`、`cangxu-inventory`、`cangxu-purchase`、`cangxu-sales`、`cangxu-dashboard`，以及全部 `database/migrations/V2~V5` SQL、前端 `frontend/src/views/cangxu/` 与 `frontend/src/api/cangxu/`。

## 3. 高并发有序加锁与幂等时序

```mermaid
sequenceDiagram
    participant C as 客户端
    participant S as SalesOrderService
    participant I as IdempotencyHelper (cx_idempotency)
    participant D as DeadlockRetryHelper
    participant Inv as InventoryCommandService
    participant DB as MySQL 8.4

    C->>S: POST /cangxu/sales-orders/{id}/approve (X-Idempotency-Key)
    S->>I: 校验请求键与摘要
    alt 已存在完成记录
        I-->>C: 直接返回缓存响应（不重复扣减）
    else 新请求
        S->>D: 进入死锁退避重试包装
        D->>Inv: 按 skuId 升序逐行锁库存
        Inv->>DB: SELECT ... FROM cx_inventory FOR UPDATE (按 sku_id ASC)
        Inv->>DB: 条件更新 reserved_qty (on_hand_qty - reserved_qty >= qty)
        alt 库存不足
            DB-->>Inv: 影响行数为 0
            Inv-->>C: 抛 4092（事务全回滚）
        else 预占成功
            Inv->>DB: 写入 cx_stock_reservation 与 cx_stock_ledger
            S->>DB: 更新销售单 PENDING_DELIVERY 并落库幂等结果
            S-->>C: 返回 200（事务提交）
        end
    end
```

## 4. 采购单与销售单状态机

```mermaid
stateDiagram-v2
    [*] --> DRAFT: 新建草稿
    DRAFT --> PENDING_APPROVAL: 提交审核
    PENDING_APPROVAL --> PENDING_RECEIPT: 采购审核通过
    PENDING_APPROVAL --> PENDING_DELIVERY: 销售审核通过(预占库存)
    PENDING_APPROVAL --> REJECTED: 驳回
    PENDING_RECEIPT --> COMPLETED: 确认收货(整单入库+写流水)
    PENDING_RECEIPT --> CANCELLED: 取消
    PENDING_DELIVERY --> COMPLETED: 确认发货(扣减预占与在库+写流水)
    PENDING_DELIVERY --> CANCELLED: 取消(释放预占+写流水)
```
