package com.cangxu.sales.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.cangxu.core.constant.CangXuConstants;
import com.cangxu.sales.domain.bo.SalesOrderSaveBo;
import com.cangxu.sales.domain.bo.SalesRejectBo;
import com.cangxu.sales.domain.vo.SalesDeliveryDetailVo;
import com.cangxu.sales.domain.vo.SalesOrderDetailVo;
import com.cangxu.sales.service.SalesOrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.PageResult;
import org.dromara.common.core.domain.R;
import org.dromara.common.log.annotation.Log;
import org.dromara.common.log.enums.BusinessType;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@Tag(name = "销售订单管理")
@RestController
@RequestMapping("/cangxu/sales-orders")
@RequiredArgsConstructor
public class SalesOrderController {

    private final SalesOrderService salesOrderService;

    @Operation(summary = "分页查询销售订单（强制按授权仓库过滤）")
    @SaCheckPermission("cx:sales:list")
    @GetMapping
    public R<PageResult<SalesOrderDetailVo>> page(@RequestParam(required = false) Long warehouseId,
                                                  @RequestParam(required = false) String status,
                                                  @RequestParam(required = false) String orderNo,
                                                  PageQuery pageQuery) {
        return R.ok(salesOrderService.queryOrderPage(warehouseId, status, orderNo, pageQuery));
    }

    @Operation(summary = "查询销售订单详情（含明细与关联出库单）")
    @SaCheckPermission("cx:sales:query")
    @GetMapping("/{id}")
    public R<SalesOrderDetailVo> detail(@PathVariable Long id) {
        return R.ok(salesOrderService.getOrderDetail(id));
    }

    @Operation(summary = "新建销售草稿")
    @SaCheckPermission("cx:sales:add")
    @Log(title = "销售订单", businessType = BusinessType.INSERT)
    @PostMapping
    public R<Long> create(@Validated @RequestBody SalesOrderSaveBo bo) {
        bo.setId(null);
        return R.ok(salesOrderService.saveDraft(bo));
    }

    @Operation(summary = "编辑销售草稿")
    @SaCheckPermission("cx:sales:edit")
    @Log(title = "销售订单", businessType = BusinessType.UPDATE)
    @PutMapping("/{id}")
    public R<Void> update(@PathVariable Long id, @Validated @RequestBody SalesOrderSaveBo bo) {
        bo.setId(id);
        salesOrderService.saveDraft(bo);
        return R.ok();
    }

    @Operation(summary = "提交销售订单审核")
    @SaCheckPermission("cx:sales:submit")
    @Log(title = "销售提交", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/submit")
    public R<Void> submit(@PathVariable Long id) {
        salesOrderService.submit(id);
        return R.ok();
    }

    @Operation(summary = "审核通过销售订单并预占库存（需携带 X-Idempotency-Key）")
    @SaCheckPermission("cx:sales:approve")
    @Log(title = "销售审核预占", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/approve")
    public R<SalesOrderDetailVo> approve(
        @PathVariable Long id,
        @Parameter(description = "客户端请求幂等键", required = true)
        @RequestHeader(value = CangXuConstants.IDEMPOTENCY_KEY_HEADER, required = false) String requestKey) {
        return R.ok(salesOrderService.approve(id, requestKey));
    }

    @Operation(summary = "驳回销售订单至草稿")
    @SaCheckPermission("cx:sales:reject")
    @Log(title = "销售驳回", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/reject")
    public R<Void> reject(@PathVariable Long id, @Validated @RequestBody SalesRejectBo bo) {
        salesOrderService.reject(id, bo.getReason());
        return R.ok();
    }

    @Operation(summary = "取消销售订单（已预占则同事务释放，需携带 X-Idempotency-Key）")
    @SaCheckPermission("cx:sales:cancel")
    @Log(title = "销售取消", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/cancel")
    public R<SalesOrderDetailVo> cancel(
        @PathVariable Long id,
        @Parameter(description = "客户端请求幂等键", required = true)
        @RequestHeader(value = CangXuConstants.IDEMPOTENCY_KEY_HEADER, required = false) String requestKey) {
        return R.ok(salesOrderService.cancel(id, requestKey));
    }

    @Operation(summary = "整单确认发货（需携带 X-Idempotency-Key）")
    @SaCheckPermission("cx:sales:deliver")
    @Log(title = "销售发货出库", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/deliver")
    public R<SalesDeliveryDetailVo> deliver(
        @PathVariable Long id,
        @Parameter(description = "客户端请求幂等键", required = true)
        @RequestHeader(value = CangXuConstants.IDEMPOTENCY_KEY_HEADER, required = false) String requestKey) {
        return R.ok(salesOrderService.deliver(id, requestKey));
    }
}
