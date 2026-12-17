package com.cangxu.master.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.cangxu.master.domain.CxWarehouse;
import com.cangxu.master.domain.bo.WarehouseSaveBo;
import com.cangxu.master.service.WarehouseService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.common.log.annotation.Log;
import org.dromara.common.log.enums.BusinessType;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "仓库管理")
@RestController
@RequestMapping("/cangxu/warehouses")
@RequiredArgsConstructor
public class WarehouseController {

    private final WarehouseService warehouseService;

    @Operation(summary = "查询当前用户获授权的仓库列表")
    @SaCheckPermission("cx:warehouse:list")
    @GetMapping
    public R<List<CxWarehouse>> list(@RequestParam(required = false) String keyword,
                                     @RequestParam(required = false) String status) {
        return R.ok(warehouseService.listAuthorized(keyword, status));
    }

    @Operation(summary = "查询仓库详情（强制校验仓库授权）")
    @SaCheckPermission("cx:warehouse:list")
    @GetMapping("/{id}")
    public R<CxWarehouse> detail(@PathVariable Long id) {
        return R.ok(warehouseService.getDetail(id));
    }

    @Operation(summary = "新增仓库")
    @SaCheckPermission("cx:warehouse:add")
    @Log(title = "仓库管理", businessType = BusinessType.INSERT)
    @PostMapping
    public R<Long> create(@Validated @RequestBody WarehouseSaveBo bo) {
        bo.setId(null);
        return R.ok(warehouseService.save(bo));
    }

    @Operation(summary = "修改仓库")
    @SaCheckPermission("cx:warehouse:edit")
    @Log(title = "仓库管理", businessType = BusinessType.UPDATE)
    @PutMapping("/{id}")
    public R<Void> update(@PathVariable Long id, @Validated @RequestBody WarehouseSaveBo bo) {
        bo.setId(id);
        warehouseService.save(bo);
        return R.ok();
    }

    @Operation(summary = "停用或启用仓库")
    @SaCheckPermission("cx:warehouse:edit")
    @Log(title = "仓库状态", businessType = BusinessType.UPDATE)
    @PutMapping("/{id}/status")
    public R<Void> changeStatus(@PathVariable Long id, @RequestParam String status) {
        warehouseService.changeStatus(id, status);
        return R.ok();
    }
}
