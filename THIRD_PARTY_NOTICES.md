# 第三方开源组件与许可声明（Third-Party Notices）

本项目「仓序（CangXu）企业进销存管理平台」基于以下开源项目构建，并完整保留上游原始版权声明与 MIT 许可证。

## 1. 直接复用底座

| 组件名称 | 上游仓库 | 固定版本 / 提交 | 许可证 | 复用与修改说明 |
|---|---|---|---|---|
| **RuoYi-Vue-Plus** | https://github.com/dromara/RuoYi-Vue-Plus | `v6.1.0` (`835246ebeb7b70ee9b5c9b8dd20c935f736be4d2`) | MIT License (`Copyright (c) 2019 RuoYi-Vue-Plus`) | 复用 `ruoyi-common-*`、`ruoyi-api`、`ruoyi-system` 与 `ruoyi-admin` 登录/Sa-Token/RBAC/操作日志/SpringDoc 基础能力；保留 `org.dromara` 包名与 `backend/LICENSE`；移除演示、工作流、AI、调度等非必要模块；独立新增 `cangxu-modules`（`com.cangxu.*`）业务模块与 Flyway 迁移配置。 |
| **plus-ui** | https://github.com/CrazyLionCat/plus-ui | `8f681f3c758cb0fdaaab13f8ba8d51b50c8acfe1` | MIT License (`Copyright (c) 2019 RuoYi-Vue-Plus`) | 复用 Vue 3 + TypeScript + Element Plus + Vite 路由、请求封装、鉴权与通用组件；保留 `frontend/LICENSE`；移除无关示例与外部控制台页面，重设计仓序品牌视觉、主导航与全部进销存业务页面。 |

## 2. 业务参考（未引入代码）

- **芋道 ERP**（`yudao-module-erp`，MIT）：参考采购、销售、审核与库存职责划分。
- **InvenTree**（`v1.7.6`，MIT）：参考库存移动、并发与测试场景设计。
- **ERPNext**（`v16.63.0`，GPL-3.0）：仅阅读库存账本思路，未引入或衍生任何代码。
- **管伊佳 ERP / jshERP**（Apache-2.0）：参考国内单据字段与流程命名。
