package com.cangxu.sales.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.cangxu.sales.domain.vo.SalesDeliveryDetailVo;
import com.cangxu.sales.service.SalesOrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.PageResult;
import org.dromara.common.core.domain.R;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.springframework.web.bind.annotation.*;

@Tag(name = "销售出库单查询")
@RestController
@RequestMapping("/cangxu/sales-deliveries")
@RequiredArgsConstructor
public class SalesDeliveryController {

    private final SalesOrderService salesOrderService;

    @Operation(summary = "分页查询销售出库单（强制按授权仓库过滤）")
    @SaCheckPermission("cx:delivery:list")
    @GetMapping
    public R<PageResult<SalesDeliveryDetailVo>> page(@RequestParam(required = false) Long warehouseId,
                                                     @RequestParam(required = false) String deliveryNo,
                                                     @RequestParam(required = false) String salesOrderNo,
                                                     PageQuery pageQuery) {
        return R.ok(salesOrderService.queryDeliveryPage(warehouseId, deliveryNo, salesOrderNo, pageQuery));
    }

    @Operation(summary = "查询销售出库单详情")
    @SaCheckPermission("cx:delivery:list")
    @GetMapping("/{id}")
    public R<SalesDeliveryDetailVo> detail(@PathVariable Long id) {
        return R.ok(salesOrderService.getDeliveryDetail(id));
    }
}
