package com.cangxu.master.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cangxu.core.constant.CangXuConstants;
import com.cangxu.master.domain.CxCustomer;
import com.cangxu.master.domain.bo.PartySaveBo;
import com.cangxu.master.domain.vo.PartyOptionVo;
import com.cangxu.master.mapper.CxCustomerMapper;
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
public class CustomerService {

    private final CxCustomerMapper customerMapper;

    public PageResult<CxCustomer> queryPage(String keyword, String status, PageQuery pageQuery) {
        Page<CxCustomer> page = customerMapper.selectPage(pageQuery.build(), buildWrapper(keyword, status));
        return PageResult.build(page.getRecords(), page.getTotal());
    }

    public List<PartyOptionVo> listOptions(String status) {
        return customerMapper.selectList(
                buildWrapper(null, status)
                    .select(CxCustomer::getId, CxCustomer::getCode, CxCustomer::getName)
            ).stream()
            .map(c -> new PartyOptionVo(c.getId(), c.getCode(), c.getName()))
            .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long save(PartySaveBo bo) {
        String code = bo.getCode().trim();
        CxCustomer dup = customerMapper.selectOne(new LambdaQueryWrapper<CxCustomer>().eq(CxCustomer::getCode, code));
        if (dup != null && !dup.getId().equals(bo.getId())) {
            throw new ServiceException("客户编码已存在：" + code);
        }
        Long opId = LoginHelper.getUserId();
        LocalDateTime now = LocalDateTime.now();
        if (bo.getId() == null) {
            CxCustomer entity = new CxCustomer();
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
            customerMapper.insert(entity);
            return entity.getId();
        }
        CxCustomer entity = customerMapper.selectById(bo.getId());
        if (entity == null) {
            throw new ServiceException("客户不存在");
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
        customerMapper.updateById(entity);
        return entity.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void changeStatus(Long id, String status) {
        CxCustomer entity = customerMapper.selectById(id);
        if (entity == null) {
            throw new ServiceException("客户不存在");
        }
        entity.setStatus(status);
        entity.setUpdateBy(LoginHelper.getUserId());
        entity.setUpdateTime(LocalDateTime.now());
        customerMapper.updateById(entity);
    }

    private LambdaQueryWrapper<CxCustomer> buildWrapper(String keyword, String status) {
        return new LambdaQueryWrapper<CxCustomer>()
            .and(StringUtils.isNotBlank(keyword), w -> w.like(CxCustomer::getCode, keyword).or().like(CxCustomer::getName, keyword))
            .eq(StringUtils.isNotBlank(status), CxCustomer::getStatus, status)
            .orderByDesc(CxCustomer::getId);
    }
}
