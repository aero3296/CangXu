package com.cangxu.master.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.cangxu.master.domain.CxCategory;
import com.cangxu.master.domain.bo.CategorySaveBo;
import com.cangxu.master.service.CategoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.common.log.annotation.Log;
import org.dromara.common.log.enums.BusinessType;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "商品分类管理")
@RestController
@RequestMapping("/cangxu/categories")
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryService categoryService;

    @Operation(summary = "查询商品分类列表")
    @SaCheckPermission("cx:category:list")
    @GetMapping
    public R<List<CxCategory>> list(@RequestParam(required = false) String keyword,
                                    @RequestParam(required = false) String status) {
        return R.ok(categoryService.list(keyword, status));
    }

    @Operation(summary = "新增商品分类")
    @SaCheckPermission("cx:category:add")
    @Log(title = "商品分类", businessType = BusinessType.INSERT)
    @PostMapping
    public R<Long> create(@Validated @RequestBody CategorySaveBo bo) {
        bo.setId(null);
        return R.ok(categoryService.save(bo));
    }

    @Operation(summary = "修改商品分类")
    @SaCheckPermission("cx:category:edit")
    @Log(title = "商品分类", businessType = BusinessType.UPDATE)
    @PutMapping("/{id}")
    public R<Void> update(@PathVariable Long id, @Validated @RequestBody CategorySaveBo bo) {
        bo.setId(id);
        categoryService.save(bo);
        return R.ok();
    }

    @Operation(summary = "停用或启用商品分类")
    @SaCheckPermission("cx:category:edit")
    @Log(title = "商品分类状态", businessType = BusinessType.UPDATE)
    @PutMapping("/{id}/status")
    public R<Void> changeStatus(@PathVariable Long id, @RequestParam String status) {
        categoryService.changeStatus(id, status);
        return R.ok();
    }
}
