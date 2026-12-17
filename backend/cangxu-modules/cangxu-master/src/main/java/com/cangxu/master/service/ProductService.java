package com.cangxu.master.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cangxu.core.constant.CangXuConstants;
import com.cangxu.core.security.WarehouseScopeGuard;
import com.cangxu.master.domain.CxCategory;
import com.cangxu.master.domain.CxProduct;
import com.cangxu.master.domain.CxSku;
import com.cangxu.master.domain.bo.ProductSaveBo;
import com.cangxu.master.domain.vo.ProductDetailVo;
import com.cangxu.master.domain.vo.SkuVo;
import com.cangxu.master.mapper.CxCategoryMapper;
import com.cangxu.master.mapper.CxProductMapper;
import com.cangxu.master.mapper.CxSkuMapper;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.core.utils.StringUtils;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.core.domain.PageResult;
import org.dromara.common.satoken.utils.LoginHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProductService {

    private final CxProductMapper productMapper;
    private final CxSkuMapper skuMapper;
    private final CxCategoryMapper categoryMapper;
    private final WarehouseScopeGuard warehouseScopeGuard;

    public PageResult<ProductDetailVo> queryPage(String keyword, Long categoryId, String status, PageQuery pageQuery) {
        LambdaQueryWrapper<CxProduct> qw = new LambdaQueryWrapper<CxProduct>()
            .and(StringUtils.isNotBlank(keyword), w -> w.like(CxProduct::getCode, keyword).or().like(CxProduct::getName, keyword).or().like(CxProduct::getBrand, keyword))
            .eq(categoryId != null, CxProduct::getCategoryId, categoryId)
            .eq(StringUtils.isNotBlank(status), CxProduct::getStatus, status)
            .orderByDesc(CxProduct::getId);

        Page<CxProduct> page = productMapper.selectPage(pageQuery.build(), qw);
        List<CxProduct> records = page.getRecords();
        if (records.isEmpty()) {
            return PageResult.build(Collections.emptyList(), page.getTotal());
        }

        Set<Long> catIds = records.stream().map(CxProduct::getCategoryId).collect(Collectors.toSet());
        Map<Long, CxCategory> catMap = categoryMapper.selectBatchIds(catIds).stream()
            .collect(Collectors.toMap(CxCategory::getId, Function.identity()));

        List<Long> productIds = records.stream().map(CxProduct::getId).toList();
        Map<Long, List<CxSku>> skuGroup = skuMapper.selectList(
                new LambdaQueryWrapper<CxSku>().in(CxSku::getProductId, productIds).orderByAsc(CxSku::getId)
            ).stream()
            .collect(Collectors.groupingBy(CxSku::getProductId));

        boolean hideCost = warehouseScopeGuard.isSalesCostHidden();
        List<ProductDetailVo> vos = records.stream()
            .map(p -> toProductVo(p, catMap.get(p.getCategoryId()), skuGroup.getOrDefault(p.getId(), List.of()), hideCost))
            .toList();

        return PageResult.build(vos, page.getTotal());
    }

    public ProductDetailVo getDetail(Long id) {
        CxProduct product = productMapper.selectById(id);
        if (product == null) {
            throw new ServiceException("商品不存在");
        }
        CxCategory category = categoryMapper.selectById(product.getCategoryId());
        List<CxSku> skus = skuMapper.selectList(
            new LambdaQueryWrapper<CxSku>().eq(CxSku::getProductId, id).orderByAsc(CxSku::getId)
        );
        return toProductVo(product, category, skus, warehouseScopeGuard.isSalesCostHidden());
    }

    public PageResult<SkuVo> searchSkus(String keyword, String status, String ids, PageQuery pageQuery) {
        boolean hideCost = warehouseScopeGuard.isSalesCostHidden();
        if (StringUtils.isNotBlank(ids)) {
            List<Long> idList = Arrays.stream(ids.split(","))
                .map(String::trim)
                .filter(StringUtils::isNotBlank)
                .map(Long::valueOf)
                .distinct()
                .limit(100)
                .toList();
            if (idList.isEmpty()) {
                return PageResult.build(List.of(), 0L);
            }
            List<SkuVo> list = skuMapper.selectSkusByIds(idList);
            if (hideCost) {
                list.forEach(s -> s.setPurchasePrice(null));
            }
            return PageResult.build(list, (long) list.size());
        }

        int pageNum = pageQuery != null && pageQuery.getPageNum() != null && pageQuery.getPageNum() > 0 ? pageQuery.getPageNum() : 1;
        int rawSize = pageQuery != null && pageQuery.getPageSize() != null && pageQuery.getPageSize() > 0 ? pageQuery.getPageSize() : 20;
        int pageSize = Math.min(rawSize, 50);
        String trimmedKeyword = StringUtils.isNotBlank(keyword) ? keyword.trim() : null;

        Page<SkuVo> page = skuMapper.selectSkuPage(new Page<>(pageNum, pageSize), trimmedKeyword, status);
        List<SkuVo> records = page.getRecords();
        if (hideCost) {
            records.forEach(s -> s.setPurchasePrice(null));
        }
        return PageResult.build(records, page.getTotal());
    }

    @Transactional(rollbackFor = Exception.class)
    public Long save(ProductSaveBo bo) {
        String code = bo.getCode().trim();
        CxProduct dup = productMapper.selectOne(new LambdaQueryWrapper<CxProduct>().eq(CxProduct::getCode, code));
        if (dup != null && !dup.getId().equals(bo.getId())) {
            throw new ServiceException("商品编码已存在：" + code);
        }
        CxCategory cat = categoryMapper.selectById(bo.getCategoryId());
        if (cat == null) {
            throw new ServiceException("所属商品分类不存在");
        }

        // 校验同单据内 SKU 编码不重复且全局唯一
        Set<String> seenSkuCodes = new HashSet<>();
        for (ProductSaveBo.SkuItemBo item : bo.getSkus()) {
            String sc = item.getSkuCode().trim();
            if (!seenSkuCodes.add(sc)) {
                throw new ServiceException("明细中存在重复的 SKU 编码：" + sc);
            }
            CxSku dupSku = skuMapper.selectOne(new LambdaQueryWrapper<CxSku>().eq(CxSku::getSkuCode, sc));
            if (dupSku != null && !dupSku.getId().equals(item.getId())) {
                throw new ServiceException("SKU 编码已存在：" + sc);
            }
        }

        Long opId = LoginHelper.getUserId();
        LocalDateTime now = LocalDateTime.now();
        CxProduct product;
        if (bo.getId() == null) {
            product = new CxProduct();
            product.setCode(code);
            product.setName(bo.getName().trim());
            product.setCategoryId(bo.getCategoryId());
            product.setBrand(bo.getBrand());
            product.setUnit(StringUtils.blankToDefault(bo.getUnit(), "件"));
            product.setStatus(StringUtils.blankToDefault(bo.getStatus(), CangXuConstants.STATUS_ENABLED));
            product.setRemark(bo.getRemark());
            product.setCreateBy(opId);
            product.setCreateTime(now);
            product.setUpdateBy(opId);
            product.setUpdateTime(now);
            productMapper.insert(product);
        } else {
            product = productMapper.selectById(bo.getId());
            if (product == null) {
                throw new ServiceException("商品不存在");
            }
            product.setCode(code);
            product.setName(bo.getName().trim());
            product.setCategoryId(bo.getCategoryId());
            product.setBrand(bo.getBrand());
            product.setUnit(StringUtils.blankToDefault(bo.getUnit(), "件"));
            product.setStatus(StringUtils.blankToDefault(bo.getStatus(), product.getStatus()));
            product.setRemark(bo.getRemark());
            product.setUpdateBy(opId);
            product.setUpdateTime(now);
            productMapper.updateById(product);
        }

        for (ProductSaveBo.SkuItemBo item : bo.getSkus()) {
            if (item.getId() == null) {
                CxSku sku = new CxSku();
                sku.setProductId(product.getId());
                sku.setSkuCode(item.getSkuCode().trim());
                sku.setSkuName(item.getSkuName().trim());
                sku.setSpecText(item.getSpecText());
                sku.setPurchasePrice(item.getPurchasePrice());
                sku.setSalePrice(item.getSalePrice());
                sku.setSafetyStock(item.getSafetyStock());
                sku.setStatus(StringUtils.blankToDefault(item.getStatus(), CangXuConstants.STATUS_ENABLED));
                sku.setCreateBy(opId);
                sku.setCreateTime(now);
                sku.setUpdateBy(opId);
                sku.setUpdateTime(now);
                skuMapper.insert(sku);
            } else {
                CxSku sku = skuMapper.selectById(item.getId());
                if (sku == null || !sku.getProductId().equals(product.getId())) {
                    throw new ServiceException("待更新的 SKU 不属于当前商品");
                }
                sku.setSkuCode(item.getSkuCode().trim());
                sku.setSkuName(item.getSkuName().trim());
                sku.setSpecText(item.getSpecText());
                sku.setPurchasePrice(item.getPurchasePrice());
                sku.setSalePrice(item.getSalePrice());
                sku.setSafetyStock(item.getSafetyStock());
                sku.setStatus(StringUtils.blankToDefault(item.getStatus(), sku.getStatus()));
                sku.setUpdateBy(opId);
                sku.setUpdateTime(now);
                skuMapper.updateById(sku);
            }
        }
        return product.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void changeStatus(Long id, String status) {
        CxProduct product = productMapper.selectById(id);
        if (product == null) {
            throw new ServiceException("商品不存在");
        }
        product.setStatus(status);
        product.setUpdateBy(LoginHelper.getUserId());
        product.setUpdateTime(LocalDateTime.now());
        productMapper.updateById(product);
    }

    private ProductDetailVo toProductVo(CxProduct p, CxCategory cat, List<CxSku> skus, boolean hideCost) {
        ProductDetailVo vo = new ProductDetailVo();
        vo.setId(p.getId());
        vo.setCode(p.getCode());
        vo.setName(p.getName());
        vo.setCategoryId(p.getCategoryId());
        vo.setCategoryName(cat == null ? null : cat.getName());
        vo.setBrand(p.getBrand());
        vo.setUnit(p.getUnit());
        vo.setStatus(p.getStatus());
        vo.setRemark(p.getRemark());
        vo.setCreateTime(p.getCreateTime());
        vo.setUpdateTime(p.getUpdateTime());
        vo.setSkus(skus.stream().map(s -> toSkuVo(s, p, hideCost)).toList());
        return vo;
    }

    private SkuVo toSkuVo(CxSku s, CxProduct p, boolean hideCost) {
        SkuVo vo = new SkuVo();
        vo.setId(s.getId());
        vo.setProductId(s.getProductId());
        if (p != null) {
            vo.setProductCode(p.getCode());
            vo.setProductName(p.getName());
        }
        vo.setSkuCode(s.getSkuCode());
        vo.setSkuName(s.getSkuName());
        vo.setSpecText(s.getSpecText());
        vo.setPurchasePrice(hideCost ? null : s.getPurchasePrice());
        vo.setSalePrice(s.getSalePrice());
        vo.setSafetyStock(s.getSafetyStock());
        vo.setStatus(s.getStatus());
        return vo;
    }
}
