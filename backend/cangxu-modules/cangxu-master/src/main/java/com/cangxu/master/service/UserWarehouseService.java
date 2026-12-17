package com.cangxu.master.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cangxu.master.domain.CxUserWarehouse;
import com.cangxu.master.domain.CxWarehouse;
import com.cangxu.master.domain.bo.WarehouseAuthSaveBo;
import com.cangxu.master.domain.vo.UserWarehouseAuthVo;
import com.cangxu.master.mapper.CxUserWarehouseMapper;
import com.cangxu.master.mapper.CxWarehouseMapper;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.system.domain.SysUser;
import org.dromara.system.mapper.SysUserMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserWarehouseService {

    private final SysUserMapper sysUserMapper;
    private final CxWarehouseMapper warehouseMapper;
    private final CxUserWarehouseMapper userWarehouseMapper;

    public List<UserWarehouseAuthVo> listUserAuths() {
        List<SysUser> users = sysUserMapper.selectList(
            new LambdaQueryWrapper<SysUser>().eq(SysUser::getDelFlag, "0").orderByAsc(SysUser::getUserId)
        );
        List<CxWarehouse> allWarehouses = warehouseMapper.selectList(null);
        Map<Long, CxWarehouse> whMap = allWarehouses.stream()
            .collect(Collectors.toMap(CxWarehouse::getId, Function.identity()));

        List<CxUserWarehouse> allAuths = userWarehouseMapper.selectList(null);
        Map<Long, List<CxUserWarehouse>> authGroup = allAuths.stream()
            .collect(Collectors.groupingBy(CxUserWarehouse::getUserId));

        return users.stream().map(u -> {
            UserWarehouseAuthVo vo = new UserWarehouseAuthVo();
            vo.setUserId(u.getUserId());
            vo.setUserName(u.getUserName());
            vo.setNickName(u.getNickName());
            vo.setStatus(u.getStatus());
            List<CxUserWarehouse> uwList = authGroup.getOrDefault(u.getUserId(), List.of());
            vo.setWarehouseIds(uwList.stream().map(CxUserWarehouse::getWarehouseId).toList());
            vo.setWarehouseNames(uwList.stream()
                .map(uw -> whMap.get(uw.getWarehouseId()))
                .filter(Objects::nonNull)
                .map(CxWarehouse::getName)
                .toList());
            return vo;
        }).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public void saveUserAuths(WarehouseAuthSaveBo bo) {
        SysUser user = sysUserMapper.selectById(bo.getUserId());
        if (user == null) {
            throw new ServiceException("目标用户不存在");
        }
        Set<Long> uniqueWhIds = new LinkedHashSet<>(bo.getWarehouseIds());
        if (!uniqueWhIds.isEmpty()) {
            List<CxWarehouse> existing = warehouseMapper.selectBatchIds(uniqueWhIds);
            if (existing.size() != uniqueWhIds.size()) {
                throw new ServiceException("包含不存在的仓库ID");
            }
        }
        userWarehouseMapper.delete(
            new LambdaQueryWrapper<CxUserWarehouse>().eq(CxUserWarehouse::getUserId, bo.getUserId())
        );
        Long opId = LoginHelper.getUserId();
        LocalDateTime now = LocalDateTime.now();
        for (Long whId : uniqueWhIds) {
            CxUserWarehouse uw = new CxUserWarehouse();
            uw.setUserId(bo.getUserId());
            uw.setWarehouseId(whId);
            uw.setCreateBy(opId);
            uw.setCreateTime(now);
            userWarehouseMapper.insert(uw);
        }
    }
}
