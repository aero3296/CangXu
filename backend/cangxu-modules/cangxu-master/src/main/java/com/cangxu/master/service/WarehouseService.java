package com.cangxu.master.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cangxu.core.constant.CangXuConstants;
import com.cangxu.core.security.WarehouseScopeGuard;
import com.cangxu.master.domain.CxWarehouse;
import com.cangxu.master.domain.bo.WarehouseSaveBo;
import com.cangxu.master.mapper.CxWarehouseMapper;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.core.utils.StringUtils;
import org.dromara.common.satoken.utils.LoginHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class WarehouseService {

    private final CxWarehouseMapper warehouseMapper;
    private final WarehouseScopeGuard warehouseScopeGuard;

    /**
     * 按当前用户获授权仓库范围查询仓库列表（管理员可查看全部）
     */
    public List<CxWarehouse> listAuthorized(String keyword, String status) {
        Set<Long> allowedIds = warehouseScopeGuard.getAuthorizedWarehouseIds();
        if (allowedIds != null && allowedIds.isEmpty()) {
            return List.of();
        }
        LambdaQueryWrapper<CxWarehouse> qw = new LambdaQueryWrapper<CxWarehouse>()
            .in(allowedIds != null, CxWarehouse::getId, allowedIds)
            .and(StringUtils.isNotBlank(keyword), w -> w.like(CxWarehouse::getCode, keyword).or().like(CxWarehouse::getName, keyword))
            .eq(StringUtils.isNotBlank(status), CxWarehouse::getStatus, status)
            .orderByAsc(CxWarehouse::getId);
        return warehouseMapper.selectList(qw);
    }

    public CxWarehouse getDetail(Long id) {
        warehouseScopeGuard.checkWarehouseAccess(id);
        CxWarehouse wh = warehouseMapper.selectById(id);
        if (wh == null) {
            throw new ServiceException("仓库不存在");
        }
        return wh;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long save(WarehouseSaveBo bo) {
        String code = bo.getCode().trim();
        CxWarehouse dup = warehouseMapper.selectOne(new LambdaQueryWrapper<CxWarehouse>().eq(CxWarehouse::getCode, code));
        if (dup != null && !dup.getId().equals(bo.getId())) {
            throw new ServiceException("仓库编码已存在：" + code);
        }
        Long opId = LoginHelper.getUserId();
        LocalDateTime now = LocalDateTime.now();
        if (bo.getId() == null) {
            CxWarehouse entity = new CxWarehouse();
            entity.setCode(code);
            entity.setName(bo.getName().trim());
            entity.setAddress(bo.getAddress());
            entity.setContact(bo.getContact());
            entity.setPhone(bo.getPhone());
            entity.setStatus(StringUtils.blankToDefault(bo.getStatus(), CangXuConstants.STATUS_ENABLED));
            entity.setRemark(bo.getRemark());
            entity.setCreateBy(opId);
            entity.setCreateTime(now);
            entity.setUpdateBy(opId);
            entity.setUpdateTime(now);
            warehouseMapper.insert(entity);
            return entity.getId();
        }
        CxWarehouse entity = warehouseMapper.selectById(bo.getId());
        if (entity == null) {
            throw new ServiceException("仓库不存在");
        }
        entity.setCode(code);
        entity.setName(bo.getName().trim());
        entity.setAddress(bo.getAddress());
        entity.setContact(bo.getContact());
        entity.setPhone(bo.getPhone());
        entity.setStatus(StringUtils.blankToDefault(bo.getStatus(), entity.getStatus()));
        entity.setRemark(bo.getRemark());
        entity.setUpdateBy(opId);
        entity.setUpdateTime(now);
        warehouseMapper.updateById(entity);
        return entity.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void changeStatus(Long id, String status) {
        CxWarehouse entity = warehouseMapper.selectById(id);
        if (entity == null) {
            throw new ServiceException("仓库不存在");
        }
        entity.setStatus(status);
        entity.setUpdateBy(LoginHelper.getUserId());
        entity.setUpdateTime(LocalDateTime.now());
        warehouseMapper.updateById(entity);
    }
}
