package com.cangxu.purchase.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.cangxu.core.constant.CangXuConstants;
import com.cangxu.purchase.domain.bo.PurchaseOrderSaveBo;
import com.cangxu.purchase.domain.bo.RejectReasonBo;
import com.cangxu.purchase.domain.vo.PurchaseOrderDetailVo;
import com.cangxu.purchase.domain.vo.PurchaseReceiptDetailVo;
import com.cangxu.purchase.service.PurchaseOrderService;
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

@Tag(name = "采购订单管理")
@RestController
@RequestMapping("/cangxu/purchase-orders")
@RequiredArgsConstructor
public class PurchaseOrderController {

    private final PurchaseOrderService purchaseOrderService;

    @Operation(summary = "分页查询采购订单（强制按授权仓库过滤）")
    @SaCheckPermission("cx:purchase:list")
    @GetMapping
    public R<PageResult<PurchaseOrderDetailVo>> page(@RequestParam(required = false) Long warehouseId,
                                                     @RequestParam(required = false) String status,
                                                     @RequestParam(required = false) String orderNo,
                                                     PageQuery pageQuery) {
        return R.ok(purchaseOrderService.queryOrderPage(warehouseId, status, orderNo, pageQuery));
    }

    @Operation(summary = "查询采购订单详情（含明细与关联入库单）")
    @SaCheckPermission("cx:purchase:query")
    @GetMapping("/{id}")
    public R<PurchaseOrderDetailVo> detail(@PathVariable Long id) {
        return R.ok(purchaseOrderService.getOrderDetail(id));
    }

    @Operation(summary = "新建采购草稿")
    @SaCheckPermission("cx:purchase:add")
    @Log(title = "采购订单", businessType = BusinessType.INSERT)
    @PostMapping
    public R<Long> create(@Validated @RequestBody PurchaseOrderSaveBo bo) {
        bo.setId(null);
        return R.ok(purchaseOrderService.saveDraft(bo));
    }

    @Operation(summary = "编辑采购草稿")
    @SaCheckPermission("cx:purchase:edit")
    @Log(title = "采购订单", businessType = BusinessType.UPDATE)
    @PutMapping("/{id}")
    public R<Void> update(@PathVariable Long id, @Validated @RequestBody PurchaseOrderSaveBo bo) {
        bo.setId(id);
        purchaseOrderService.saveDraft(bo);
        return R.ok();
    }

    @Operation(summary = "提交采购订单审核")
    @SaCheckPermission("cx:purchase:submit")
    @Log(title = "采购提交", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/submit")
    public R<Void> submit(@PathVariable Long id) {
        purchaseOrderService.submit(id);
        return R.ok();
    }

    @Operation(summary = "审核通过采购订单（不增加库存）")
    @SaCheckPermission("cx:purchase:approve")
    @Log(title = "采购审核", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/approve")
    public R<Void> approve(@PathVariable Long id) {
        purchaseOrderService.approve(id);
        return R.ok();
    }

    @Operation(summary = "驳回采购订单至草稿")
    @SaCheckPermission("cx:purchase:reject")
    @Log(title = "采购驳回", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/reject")
    public R<Void> reject(@PathVariable Long id, @Validated @RequestBody RejectReasonBo bo) {
        purchaseOrderService.reject(id, bo.getReason());
        return R.ok();
    }

    @Operation(summary = "取消采购订单（入库前可取消）")
    @SaCheckPermission("cx:purchase:cancel")
    @Log(title = "采购取消", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/cancel")
    public R<Void> cancel(@PathVariable Long id) {
        purchaseOrderService.cancel(id);
        return R.ok();
    }

    @Operation(summary = "整单确认收货（需携带幂等键 X-Idempotency-Key）")
    @SaCheckPermission("cx:purchase:receive")
    @Log(title = "采购收货入库", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/receive")
    public R<PurchaseReceiptDetailVo> receive(
        @PathVariable Long id,
        @Parameter(description = "客户端请求幂等键", required = true)
        @RequestHeader(value = CangXuConstants.IDEMPOTENCY_KEY_HEADER, required = false) String requestKey) {
        return R.ok(purchaseOrderService.receive(id, requestKey));
    }
}
