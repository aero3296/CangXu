package com.cangxu.master.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cangxu.core.constant.CangXuConstants;
import com.cangxu.master.domain.CxSupplier;
import com.cangxu.master.domain.bo.PartySaveBo;
import com.cangxu.master.domain.vo.PartyOptionVo;
import com.cangxu.master.mapper.CxSupplierMapper;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.core.utils.StringUtils;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.core.domain.PageResult;
import org.dromara.common.satoken.utils.LoginHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class SupplierService {

    private final CxSupplierMapper supplierMapper;

    public PageResult<CxSupplier> queryPage(String keyword, String status, PageQuery pageQuery) {
        Page<CxSupplier> page = supplierMapper.selectPage(pageQuery.build(), buildWrapper(keyword, status));
        return PageResult.build(page.getRecords(), page.getTotal());
    }

    public List<PartyOptionVo> listOptions(String status) {
        return supplierMapper.selectList(
                buildWrapper(null, status)
                    .select(CxSupplier::getId, CxSupplier::getCode, CxSupplier::getName)
            ).stream()
            .map(s -> new PartyOptionVo(s.getId(), s.getCode(), s.getName()))
            .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long save(PartySaveBo bo) {
        String code = bo.getCode().trim();
        CxSupplier dup = supplierMapper.selectOne(new LambdaQueryWrapper<CxSupplier>().eq(CxSupplier::getCode, code));
        if (dup != null && !dup.getId().equals(bo.getId())) {
            throw new ServiceException("供应商编码已存在：" + code);
        }
        Long opId = LoginHelper.getUserId();
        LocalDateTime now = LocalDateTime.now();
        if (bo.getId() == null) {
            CxSupplier entity = new CxSupplier();
            entity.setCode(code);
            entity.setName(bo.getName().trim());
            entity.setContact(bo.getContact());
            entity.setPhone(bo.getPhone());
            entity.setAddress(bo.getAddress());
            entity.setStatus(StringUtils.blankToDefault(bo.getStatus(), CangXuConstants.STATUS_ENABLED));
            entity.setRemark(bo.getRemark());
            entity.setCreateBy(opId);
            entity.setCreateTime(now);
            entity.setUpdateBy(opId);
            entity.setUpdateTime(now);
            supplierMapper.insert(entity);
            return entity.getId();
        }
        CxSupplier entity = supplierMapper.selectById(bo.getId());
        if (entity == null) {
            throw new ServiceException("供应商不存在");
        }
        entity.setCode(code);
        entity.setName(bo.getName().trim());
        entity.setContact(bo.getContact());
        entity.setPhone(bo.getPhone());
        entity.setAddress(bo.getAddress());
        entity.setStatus(StringUtils.blankToDefault(bo.getStatus(), entity.getStatus()));
        entity.setRemark(bo.getRemark());
        entity.setUpdateBy(opId);
        entity.setUpdateTime(now);
        supplierMapper.updateById(entity);
        return entity.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void changeStatus(Long id, String status) {
        CxSupplier entity = supplierMapper.selectById(id);
        if (entity == null) {
            throw new ServiceException("供应商不存在");
        }
        entity.setStatus(status);
        entity.setUpdateBy(LoginHelper.getUserId());
        entity.setUpdateTime(LocalDateTime.now());
        supplierMapper.updateById(entity);
    }

    private LambdaQueryWrapper<CxSupplier> buildWrapper(String keyword, String status) {
        return new LambdaQueryWrapper<CxSupplier>()
            .and(StringUtils.isNotBlank(keyword), w -> w.like(CxSupplier::getCode, keyword).or().like(CxSupplier::getName, keyword))
            .eq(StringUtils.isNotBlank(status), CxSupplier::getStatus, status)
            .orderByDesc(CxSupplier::getId);
    }
}
