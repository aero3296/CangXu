package com.cangxu.master.security;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cangxu.core.constant.CangXuConstants;
import com.cangxu.core.exception.CangXuErrorCode;
import com.cangxu.core.security.WarehouseScopeGuard;
import com.cangxu.master.domain.CxUserWarehouse;
import com.cangxu.master.mapper.CxUserWarehouseMapper;
import lombok.RequiredArgsConstructor;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.system.api.model.LoginUser;
import org.dromara.system.api.domain.RoleDTO;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 基于 cx_user_warehouse 的仓库数据权限守卫实现。
 */
@Component
@RequiredArgsConstructor
public class WarehouseScopeGuardImpl implements WarehouseScopeGuard {

    private final CxUserWarehouseMapper userWarehouseMapper;

    @Override
    public Set<Long> getAuthorizedWarehouseIds() {
        LoginUser loginUser = LoginHelper.getLoginUser();
        if (loginUser == null) {
            return Collections.emptySet();
        }
        if (LoginHelper.isSuperAdmin(loginUser.getUserId())) {
            return null;
        }
        return userWarehouseMapper.selectList(
                new LambdaQueryWrapper<CxUserWarehouse>()
                    .eq(CxUserWarehouse::getUserId, loginUser.getUserId())
            ).stream()
            .map(CxUserWarehouse::getWarehouseId)
            .collect(Collectors.toSet());
    }

    @Override
    public void checkWarehouseAccess(Long warehouseId) {
        if (warehouseId == null) {
            throw CangXuErrorCode.WAREHOUSE_ACCESS_DENIED.toException("目标仓库不能为空");
        }
        Set<Long> allowed = getAuthorizedWarehouseIds();
        if (allowed == null) {
            return;
        }
        if (!allowed.contains(warehouseId)) {
            throw CangXuErrorCode.WAREHOUSE_ACCESS_DENIED.toException("无权访问该仓库数据（warehouseId=" + warehouseId + "）");
        }
    }

    @Override
    public boolean isSalesCostHidden() {
        LoginUser loginUser = LoginHelper.getLoginUser();
        if (loginUser == null) {
            return true;
        }
        if (LoginHelper.isSuperAdmin(loginUser.getUserId())) {
            return false;
        }
        Set<String> roleKeys = loginUser.getRoles() == null
            ? Collections.emptySet()
            : loginUser.getRoles().stream().map(RoleDTO::getRoleKey).collect(Collectors.toSet());
        // 白名单制：仅超级管理员、管理员、采购员、经营负责人可查看采购成本；仓管、销售及其他角色默认隐藏
        boolean canViewCost = roleKeys.contains(CangXuConstants.ROLE_ADMIN)
            || roleKeys.contains("superadmin")
            || roleKeys.contains(CangXuConstants.ROLE_BUYER)
            || roleKeys.contains(CangXuConstants.ROLE_MANAGER);
        return !canViewCost;
    }
}
