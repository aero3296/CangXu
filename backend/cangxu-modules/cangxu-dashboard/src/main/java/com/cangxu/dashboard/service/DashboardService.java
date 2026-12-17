package com.cangxu.dashboard.service;

import com.cangxu.core.security.WarehouseScopeGuard;
import com.cangxu.dashboard.domain.vo.DashboardOverviewVo;
import com.cangxu.dashboard.mapper.DashboardQueryMapper;
import com.cangxu.purchase.domain.enums.PurchaseOrderStatus;
import com.cangxu.sales.domain.enums.SalesOrderStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DashboardService {

    private final DashboardQueryMapper dashboardQueryMapper;
    private final WarehouseScopeGuard warehouseScopeGuard;

    @Transactional(readOnly = true)
    public DashboardOverviewVo overview(Long warehouseId, LocalDate startDate, LocalDate endDate) {
        if (warehouseId != null) {
            warehouseScopeGuard.checkWarehouseAccess(warehouseId);
        }
        Set<Long> allowedWhIds = warehouseScopeGuard.getAuthorizedWarehouseIds();
        boolean hidePurchaseCost = warehouseScopeGuard.isSalesCostHidden();

        LocalDate end = endDate != null ? endDate : LocalDate.now();
        LocalDate start = startDate != null ? startDate : end.minusDays(6);
        LocalDateTime startDt = start.atStartOfDay();
        LocalDateTime endDt = end.atTime(LocalTime.MAX);

        DashboardOverviewVo vo = new DashboardOverviewVo();
        if (allowedWhIds != null && allowedWhIds.isEmpty()) {
            vo.setPurchaseInAmount(hidePurchaseCost ? null : BigDecimal.ZERO);
            vo.setSalesOutAmount(BigDecimal.ZERO);
            vo.setTrendDates(List.of());
            vo.setPurchaseTrendAmounts(hidePurchaseCost ? null : List.of());
            vo.setSalesTrendAmounts(List.of());
            vo.setTodoItems(List.of());
            vo.setLowStockItems(List.of());
            return vo;
        }

        // 1. 销售出库金额与按日分组聚合
        Map<LocalDate, BigDecimal> salesByDay = dashboardQueryMapper.sumSalesDaily(warehouseId, allowedWhIds, startDt, endDt)
            .stream()
            .collect(Collectors.toMap(DashboardQueryMapper.DailyAmountRow::getBizDate, DashboardQueryMapper.DailyAmountRow::getAmount, BigDecimal::add));
        BigDecimal salesOutAmount = salesByDay.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        vo.setSalesOutAmount(salesOutAmount);

        // 2. 采购入库金额与按日分组聚合（非白名单角色置 null 且不查库）
        Map<LocalDate, BigDecimal> purchaseByDay = Map.of();
        if (hidePurchaseCost) {
            vo.setPurchaseInAmount(null);
        } else {
            purchaseByDay = dashboardQueryMapper.sumPurchaseDaily(warehouseId, allowedWhIds, startDt, endDt)
                .stream()
                .collect(Collectors.toMap(DashboardQueryMapper.DailyAmountRow::getBizDate, DashboardQueryMapper.DailyAmountRow::getAmount, BigDecimal::add));
            vo.setPurchaseInAmount(purchaseByDay.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add));
        }

        List<String> dates = new ArrayList<>();
        List<BigDecimal> pTrend = hidePurchaseCost ? null : new ArrayList<>();
        List<BigDecimal> sTrend = new ArrayList<>();
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            dates.add(d.toString());
            if (pTrend != null) {
                pTrend.add(purchaseByDay.getOrDefault(d, BigDecimal.ZERO));
            }
            sTrend.add(salesByDay.getOrDefault(d, BigDecimal.ZERO));
        }
        vo.setTrendDates(dates);
        vo.setPurchaseTrendAmounts(pTrend);
        vo.setSalesTrendAmounts(sTrend);

        // 3. SQL 聚合库存总量与数据库侧 Top 20 低库存预警
        DashboardQueryMapper.InventorySumRow invSum = dashboardQueryMapper.sumInventoryTotals(warehouseId, allowedWhIds);
        long totalOnHand = invSum != null && invSum.getTotalOnHandQty() != null ? invSum.getTotalOnHandQty() : 0L;
        long totalReserved = invSum != null && invSum.getTotalReservedQty() != null ? invSum.getTotalReservedQty() : 0L;
        vo.setTotalOnHandQty(totalOnHand);
        vo.setTotalReservedQty(totalReserved);
        vo.setTotalAvailableQty(totalOnHand - totalReserved);

        vo.setLowStockCount((int) dashboardQueryMapper.countLowStock(warehouseId, allowedWhIds));
        vo.setLowStockItems(dashboardQueryMapper.selectTopLowStocks(warehouseId, allowedWhIds));

        // 4. SQL 分组统计待办单据数与数据库侧 Top 20 待办列表
        Map<String, Long> poCounts = dashboardQueryMapper.countPurchaseTodos(warehouseId, allowedWhIds)
            .stream()
            .collect(Collectors.toMap(DashboardQueryMapper.StatusCountRow::getStatus, DashboardQueryMapper.StatusCountRow::getCnt, Long::sum));
        Map<String, Long> soCounts = dashboardQueryMapper.countSalesTodos(warehouseId, allowedWhIds)
            .stream()
            .collect(Collectors.toMap(DashboardQueryMapper.StatusCountRow::getStatus, DashboardQueryMapper.StatusCountRow::getCnt, Long::sum));

        vo.setPendingPurchaseApprovalCount(poCounts.getOrDefault(PurchaseOrderStatus.PENDING_APPROVAL.name(), 0L));
        vo.setPendingPurchaseReceiptCount(poCounts.getOrDefault(PurchaseOrderStatus.PENDING_RECEIPT.name(), 0L));
        vo.setPendingSalesApprovalCount(soCounts.getOrDefault(SalesOrderStatus.PENDING_APPROVAL.name(), 0L));
        vo.setPendingSalesDeliveryCount(soCounts.getOrDefault(SalesOrderStatus.PENDING_DELIVERY.name(), 0L));

        List<DashboardOverviewVo.TodoItemVo> todoItems = new ArrayList<>();
        todoItems.addAll(dashboardQueryMapper.selectTopPurchaseTodos(warehouseId, allowedWhIds));
        todoItems.addAll(dashboardQueryMapper.selectTopSalesTodos(warehouseId, allowedWhIds));
        todoItems.sort(Comparator.comparing(DashboardOverviewVo.TodoItemVo::getCreateTime, Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(DashboardOverviewVo.TodoItemVo::getOrderId, Comparator.nullsLast(Comparator.reverseOrder())));
        vo.setTodoItems(todoItems.stream().limit(20).toList());
        return vo;
    }
}
