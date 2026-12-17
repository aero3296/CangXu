package com.cangxu.master.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.cangxu.master.domain.bo.WarehouseAuthSaveBo;
import com.cangxu.master.domain.vo.UserWarehouseAuthVo;
import com.cangxu.master.service.UserWarehouseService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.common.log.annotation.Log;
import org.dromara.common.log.enums.BusinessType;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "仓库权限授权")
@RestController
@RequestMapping("/cangxu/warehouse-auth")
@RequiredArgsConstructor
public class UserWarehouseController {

    private final UserWarehouseService userWarehouseService;

    @Operation(summary = "查询用户及仓库授权列表")
    @SaCheckPermission("cx:warehouseAuth:list")
    @GetMapping
    public R<List<UserWarehouseAuthVo>> list() {
        return R.ok(userWarehouseService.listUserAuths());
    }

    @Operation(summary = "保存用户仓库授权")
    @SaCheckPermission("cx:warehouseAuth:edit")
    @Log(title = "仓库授权", businessType = BusinessType.GRANT)
    @PutMapping
    public R<Void> save(@Validated @RequestBody WarehouseAuthSaveBo bo) {
        userWarehouseService.saveUserAuths(bo);
        return R.ok();
    }
}
