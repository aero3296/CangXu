package com.cangxu.inventory.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.cangxu.inventory.domain.vo.InventoryStockVo;
import com.cangxu.inventory.domain.vo.ReconcileReportVo;
import com.cangxu.inventory.domain.vo.StockAvailableSummaryVo;
import com.cangxu.inventory.domain.vo.StockLedgerVo;
import com.cangxu.inventory.domain.vo.StockReservationVo;
import com.cangxu.inventory.service.InventoryQueryService;
import com.cangxu.inventory.service.InventoryReconcileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.PageResult;
import org.dromara.common.core.domain.R;
import org.dromara.common.log.annotation.Log;
import org.dromara.common.log.enums.BusinessType;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

@Tag(name = "实时库存与流水")
@RestController
@RequestMapping("/cangxu/inventory")
@RequiredArgsConstructor
public class InventoryQueryController {

    private final InventoryQueryService inventoryQueryService;
    private final InventoryReconcileService reconcileService;

    @Operation(summary = "分页查询实时库存（强制按授权仓库过滤）")
    @SaCheckPermission("cx:inventory:list")
    @GetMapping("/stocks")
    public R<PageResult<InventoryStockVo>> stocks(@RequestParam(required = false) Long warehouseId,
                                                  @RequestParam(required = false) String keyword,
                                                  @RequestParam(required = false) Boolean lowStockOnly,
                                                  PageQuery pageQuery) {
        return R.ok(inventoryQueryService.queryStocks(warehouseId, keyword, lowStockOnly, pageQuery));
    }

    @Operation(summary = "批量查询指定仓库下多个SKU的实时可用库存摘要（用于开单提示）")
    @SaCheckPermission(value = {"cx:inventory:list", "cx:sales:add", "cx:sales:edit", "cx:sales:query", "cx:sales:approve"}, mode = SaMode.OR)
    @GetMapping("/stocks/batch-available")
    public R<Map<String, StockAvailableSummaryVo>> batchAvailable(@RequestParam Long warehouseId,
                                                                  @RequestParam String skuIds) {
        List<Long> ids = Arrays.stream(skuIds.split(","))
            .map(String::trim)
            .filter(s -> !s.isEmpty())
            .map(Long::valueOf)
            .distinct()
            .limit(200)
            .toList();
        return R.ok(inventoryQueryService.batchAvailable(warehouseId, ids));
    }

    @Operation(summary = "按商品查询分仓库存（强制按授权仓库过滤）")
    @SaCheckPermission(value = {"cx:inventory:list", "cx:product:query"}, mode = SaMode.OR)
    @GetMapping("/stocks/by-product/{productId}")
    public R<List<InventoryStockVo>> byProduct(@PathVariable Long productId) {
        return R.ok(inventoryQueryService.queryByProduct(productId));
    }

    @Operation(summary = "分页查询库存变动流水（强制按授权仓库过滤）")
    @SaCheckPermission("cx:ledger:list")
    @GetMapping("/ledgers")
    public R<PageResult<StockLedgerVo>> ledgers(@RequestParam(required = false) Long warehouseId,
                                                @RequestParam(required = false) String keyword,
                                                @RequestParam(required = false) String actionType,
                                                @RequestParam(required = false) String sourceOrderNo,
                                                @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime startTime,
                                                @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime endTime,
                                                PageQuery pageQuery) {
        return R.ok(inventoryQueryService.queryLedgers(warehouseId, keyword, actionType, sourceOrderNo, startTime, endTime, pageQuery));
    }

    @Operation(summary = "分页查询库存预占明细（强制按授权仓库过滤）")
    @SaCheckPermission("cx:inventory:list")
    @GetMapping("/reservations")
    public R<PageResult<StockReservationVo>> reservations(@RequestParam(required = false) Long warehouseId,
                                                          @RequestParam(required = false) Long skuId,
                                                          @RequestParam(required = false) String status,
                                                          PageQuery pageQuery) {
        return R.ok(inventoryQueryService.queryReservations(warehouseId, skuId, status, pageQuery));
    }

    @Operation(summary = "查看库存独立对账报告（只读）")
    @SaCheckPermission("cx:reconcile:view")
    @GetMapping("/reconcile")
    public R<ReconcileReportVo> reconcileView(@RequestParam(required = false) Long warehouseId) {
        return R.ok(reconcileService.reconcile(warehouseId));
    }

    @Operation(summary = "执行库存独立对账（只读，不自动改库）")
    @SaCheckPermission("cx:reconcile:run")
    @Log(title = "库存独立对账", businessType = BusinessType.OTHER)
    @PostMapping("/reconcile/run")
    public R<ReconcileReportVo> reconcileRun(@RequestParam(required = false) Long warehouseId) {
        return R.ok(reconcileService.reconcile(warehouseId));
    }
}
