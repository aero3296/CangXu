package com.cangxu.core.security;

import java.util.Set;

/**
 * 仓库数据权限守卫接口。
 * 后端所有列表、详情、统计及写入操作均必须通过该守卫校验当前登录用户对仓库的访问范围。
 */
public interface WarehouseScopeGuard {

    /**
     * 获取当前登录用户获授权的仓库 ID 集合；超级管理员返回 null 表示不限仓库。
     */
    Set<Long> getAuthorizedWarehouseIds();

    /**
     * 校验当前登录用户是否有权访问指定仓库，无权时抛出 ServiceException。
     */
    void checkWarehouseAccess(Long warehouseId);

    /**
     * 判断当前登录用户是否仅具备销售角色（不应看到采购成本）。
     */
    boolean isSalesCostHidden();
}
