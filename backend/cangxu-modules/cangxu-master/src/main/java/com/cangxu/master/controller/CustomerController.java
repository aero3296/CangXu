package com.cangxu.master.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.cangxu.master.domain.CxCustomer;
import com.cangxu.master.domain.bo.PartySaveBo;
import com.cangxu.master.domain.vo.PartyOptionVo;
import com.cangxu.master.service.CustomerService;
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

@Tag(name = "客户管理")
@RestController
@RequestMapping("/cangxu/customers")
@RequiredArgsConstructor
public class CustomerController {

    private final CustomerService customerService;

    @Operation(summary = "分页查询客户")
    @SaCheckPermission("cx:customer:list")
    @GetMapping
    public R<PageResult<CxCustomer>> page(@RequestParam(required = false) String keyword,
                                             @RequestParam(required = false) String status,
                                             PageQuery pageQuery) {
        return R.ok(customerService.queryPage(keyword, status, pageQuery));
    }

    @Operation(summary = "查询全部可用客户轻量化选项（供销售单下拉）")
    @SaCheckPermission(value = {"cx:customer:list", "cx:sales:add", "cx:sales:edit"}, mode = SaMode.OR)
    @GetMapping("/options")
    public R<List<PartyOptionVo>> options(@RequestParam(required = false) String status) {
        return R.ok(customerService.listOptions(status));
    }

    @Operation(summary = "新增客户")
    @SaCheckPermission("cx:customer:add")
    @Log(title = "客户管理", businessType = BusinessType.INSERT)
    @PostMapping
    public R<Long> create(@Validated @RequestBody PartySaveBo bo) {
        bo.setId(null);
        return R.ok(customerService.save(bo));
    }

    @Operation(summary = "修改客户")
    @SaCheckPermission("cx:customer:edit")
    @Log(title = "客户管理", businessType = BusinessType.UPDATE)
    @PutMapping("/{id}")
    public R<Void> update(@PathVariable Long id, @Validated @RequestBody PartySaveBo bo) {
        bo.setId(id);
        customerService.save(bo);
        return R.ok();
    }

    @Operation(summary = "停用或启用客户")
    @SaCheckPermission("cx:customer:edit")
    @Log(title = "客户状态", businessType = BusinessType.UPDATE)
    @PutMapping("/{id}/status")
    public R<Void> changeStatus(@PathVariable Long id, @RequestParam String status) {
        customerService.changeStatus(id, status);
        return R.ok();
    }
}
