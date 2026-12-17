package com.cangxu.master.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.cangxu.master.domain.bo.ProductSaveBo;
import com.cangxu.master.domain.vo.ProductDetailVo;
import com.cangxu.master.domain.vo.SkuVo;
import com.cangxu.master.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.PageResult;
import org.dromara.common.core.domain.R;
import org.dromara.common.log.annotation.Log;
import org.dromara.common.log.enums.BusinessType;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "商品与SKU管理")
@RestController
@RequestMapping("/cangxu")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService productService;

    @Operation(summary = "分页查询商品及SKU")
    @SaCheckPermission("cx:product:list")
    @GetMapping("/products")
    public R<PageResult<ProductDetailVo>> page(@RequestParam(required = false) String keyword,
                                                  @RequestParam(required = false) Long categoryId,
                                                  @RequestParam(required = false) String status,
                                                  PageQuery pageQuery) {
        return R.ok(productService.queryPage(keyword, categoryId, status, pageQuery));
    }

    @Operation(summary = "查询商品详情及SKU规格")
    @SaCheckPermission("cx:product:query")
    @GetMapping("/products/{id}")
    public R<ProductDetailVo> detail(@PathVariable Long id) {
        return R.ok(productService.getDetail(id));
    }

    @Operation(summary = "新增商品与SKU")
    @SaCheckPermission("cx:product:add")
    @Log(title = "商品管理", businessType = BusinessType.INSERT)
    @PostMapping("/products")
    public R<Long> create(@Validated @RequestBody ProductSaveBo bo) {
        bo.setId(null);
        return R.ok(productService.save(bo));
    }

    @Operation(summary = "修改商品与SKU")
    @SaCheckPermission("cx:product:edit")
    @Log(title = "商品管理", businessType = BusinessType.UPDATE)
    @PutMapping("/products/{id}")
    public R<Void> update(@PathVariable Long id, @Validated @RequestBody ProductSaveBo bo) {
        bo.setId(id);
        productService.save(bo);
        return R.ok();
    }

    @Operation(summary = "停用或启用商品")
    @SaCheckPermission("cx:product:status")
    @Log(title = "商品状态", businessType = BusinessType.UPDATE)
    @PutMapping("/products/{id}/status")
    public R<Void> changeStatus(@PathVariable Long id, @RequestParam String status) {
        productService.changeStatus(id, status);
        return R.ok();
    }

    @Operation(summary = "分页搜索SKU（供单据选品，支持SKU/商品编码与名称，自动按角色过滤采购成本）")
    @SaCheckPermission(value = {"cx:product:list", "cx:purchase:add", "cx:purchase:edit", "cx:sales:add", "cx:sales:edit"}, mode = SaMode.OR)
    @GetMapping("/skus")
    public R<PageResult<SkuVo>> searchSkus(@RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) String status,
                                           @RequestParam(required = false) String ids,
                                           PageQuery pageQuery) {
        return R.ok(productService.searchSkus(keyword, status, ids, pageQuery));
    }
}
