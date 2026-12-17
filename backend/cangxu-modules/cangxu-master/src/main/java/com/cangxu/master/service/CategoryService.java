package com.cangxu.master.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cangxu.core.constant.CangXuConstants;
import com.cangxu.master.domain.CxCategory;
import com.cangxu.master.domain.bo.CategorySaveBo;
import com.cangxu.master.mapper.CxCategoryMapper;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.core.utils.StringUtils;
import org.dromara.common.satoken.utils.LoginHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CategoryService {

    private final CxCategoryMapper categoryMapper;

    public List<CxCategory> list(String keyword, String status) {
        LambdaQueryWrapper<CxCategory> qw = new LambdaQueryWrapper<CxCategory>()
            .and(StringUtils.isNotBlank(keyword), w -> w.like(CxCategory::getCode, keyword).or().like(CxCategory::getName, keyword))
            .eq(StringUtils.isNotBlank(status), CxCategory::getStatus, status)
            .orderByAsc(CxCategory::getSortOrder)
            .orderByAsc(CxCategory::getId);
        return categoryMapper.selectList(qw);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long save(CategorySaveBo bo) {
        String code = bo.getCode().trim();
        CxCategory existing = categoryMapper.selectOne(
            new LambdaQueryWrapper<CxCategory>().eq(CxCategory::getCode, code)
        );
        if (existing != null && !existing.getId().equals(bo.getId())) {
            throw new ServiceException("分类编码已存在：" + code);
        }
        Long opId = LoginHelper.getUserId();
        LocalDateTime now = LocalDateTime.now();
        if (bo.getId() == null) {
            CxCategory entity = new CxCategory();
            entity.setCode(code);
            entity.setName(bo.getName().trim());
            entity.setParentId(bo.getParentId() == null ? 0L : bo.getParentId());
            entity.setSortOrder(bo.getSortOrder() == null ? 0 : bo.getSortOrder());
            entity.setStatus(StringUtils.blankToDefault(bo.getStatus(), CangXuConstants.STATUS_ENABLED));
            entity.setRemark(bo.getRemark());
            entity.setCreateBy(opId);
            entity.setCreateTime(now);
            entity.setUpdateBy(opId);
            entity.setUpdateTime(now);
            categoryMapper.insert(entity);
            return entity.getId();
        }
        CxCategory entity = categoryMapper.selectById(bo.getId());
        if (entity == null) {
            throw new ServiceException("分类不存在");
        }
        entity.setCode(code);
        entity.setName(bo.getName().trim());
        entity.setParentId(bo.getParentId() == null ? 0L : bo.getParentId());
        entity.setSortOrder(bo.getSortOrder() == null ? 0 : bo.getSortOrder());
        entity.setStatus(StringUtils.blankToDefault(bo.getStatus(), entity.getStatus()));
        entity.setRemark(bo.getRemark());
        entity.setUpdateBy(opId);
        entity.setUpdateTime(now);
        categoryMapper.updateById(entity);
        return entity.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void changeStatus(Long id, String status) {
        CxCategory entity = categoryMapper.selectById(id);
        if (entity == null) {
            throw new ServiceException("分类不存在");
        }
        entity.setStatus(status);
        entity.setUpdateBy(LoginHelper.getUserId());
        entity.setUpdateTime(LocalDateTime.now());
        categoryMapper.updateById(entity);
    }
}
