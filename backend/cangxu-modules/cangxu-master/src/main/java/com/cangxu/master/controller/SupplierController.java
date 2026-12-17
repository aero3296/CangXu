package com.cangxu.master.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.cangxu.master.domain.CxSupplier;
import com.cangxu.master.domain.bo.PartySaveBo;
import com.cangxu.master.domain.vo.PartyOptionVo;
import com.cangxu.master.service.SupplierService;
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

@Tag(name = "供应商管理")
@RestController
@RequestMapping("/cangxu/suppliers")
@RequiredArgsConstructor
public class SupplierController {

    private final SupplierService supplierService;

    @Operation(summary = "分页查询供应商")
    @SaCheckPermission("cx:supplier:list")
    @GetMapping
    public R<PageResult<CxSupplier>> page(@RequestParam(required = false) String keyword,
                                             @RequestParam(required = false) String status,
                                             PageQuery pageQuery) {
        return R.ok(supplierService.queryPage(keyword, status, pageQuery));
    }

    @Operation(summary = "查询全部可用供应商轻量化选项（供采购单下拉）")
    @SaCheckPermission(value = {"cx:supplier:list", "cx:purchase:add", "cx:purchase:edit"}, mode = SaMode.OR)
    @GetMapping("/options")
    public R<List<PartyOptionVo>> options(@RequestParam(required = false) String status) {
        return R.ok(supplierService.listOptions(status));
    }

    @Operation(summary = "新增供应商")
    @SaCheckPermission("cx:supplier:add")
    @Log(title = "供应商管理", businessType = BusinessType.INSERT)
    @PostMapping
    public R<Long> create(@Validated @RequestBody PartySaveBo bo) {
        bo.setId(null);
        return R.ok(supplierService.save(bo));
    }

    @Operation(summary = "修改供应商")
    @SaCheckPermission("cx:supplier:edit")
    @Log(title = "供应商管理", businessType = BusinessType.UPDATE)
    @PutMapping("/{id}")
    public R<Void> update(@PathVariable Long id, @Validated @RequestBody PartySaveBo bo) {
        bo.setId(id);
        supplierService.save(bo);
        return R.ok();
    }

    @Operation(summary = "停用或启用供应商")
    @SaCheckPermission("cx:supplier:edit")
    @Log(title = "供应商状态", businessType = BusinessType.UPDATE)
    @PutMapping("/{id}/status")
    public R<Void> changeStatus(@PathVariable Long id, @RequestParam String status) {
        supplierService.changeStatus(id, status);
        return R.ok();
    }
}
