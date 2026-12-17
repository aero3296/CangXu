package com.cangxu.core.constant;

/**
 * 仓序（CangXu）业务基础常量
 */
public final class CangXuConstants {

    private CangXuConstants() {
    }

    /** 幂等请求头名称 */
    public static final String IDEMPOTENCY_KEY_HEADER = "X-Idempotency-Key";

    /** 状态：启用 */
    public static final String STATUS_ENABLED = "0";

    /** 状态：停用 */
    public static final String STATUS_DISABLED = "1";

    /** 超级管理员角色标识（沿用框架内置） */
    public static final String ROLE_ADMIN = "superadmin";

    /** 角色：采购员 */
    public static final String ROLE_BUYER = "buyer";

    /** 角色：销售员 */
    public static final String ROLE_SALES = "sales";

    /** 角色：仓管员 */
    public static final String ROLE_KEEPER = "warehouse_keeper";

    /** 角色：经营负责人 */
    public static final String ROLE_MANAGER = "manager";
}
