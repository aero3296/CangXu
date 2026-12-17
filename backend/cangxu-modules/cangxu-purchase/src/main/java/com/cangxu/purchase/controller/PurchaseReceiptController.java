package com.cangxu.purchase.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.cangxu.purchase.domain.vo.PurchaseReceiptDetailVo;
import com.cangxu.purchase.service.PurchaseOrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.PageResult;
import org.dromara.common.core.domain.R;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.springframework.web.bind.annotation.*;

@Tag(name = "采购入库单查询")
@RestController
@RequestMapping("/cangxu/purchase-receipts")
@RequiredArgsConstructor
public class PurchaseReceiptController {

    private final PurchaseOrderService purchaseOrderService;

    @Operation(summary = "分页查询采购入库单（强制按授权仓库过滤）")
    @SaCheckPermission("cx:receipt:list")
    @GetMapping
    public R<PageResult<PurchaseReceiptDetailVo>> page(@RequestParam(required = false) Long warehouseId,
                                                       @RequestParam(required = false) String receiptNo,
                                                       @RequestParam(required = false) String purchaseOrderNo,
                                                       PageQuery pageQuery) {
        return R.ok(purchaseOrderService.queryReceiptPage(warehouseId, receiptNo, purchaseOrderNo, pageQuery));
    }

    @Operation(summary = "查询采购入库单详情")
    @SaCheckPermission("cx:receipt:list")
    @GetMapping("/{id}")
    public R<PurchaseReceiptDetailVo> detail(@PathVariable Long id) {
        return R.ok(purchaseOrderService.getReceiptDetail(id));
    }
}
