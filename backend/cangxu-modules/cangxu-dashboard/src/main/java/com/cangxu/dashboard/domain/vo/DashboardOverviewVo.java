package com.cangxu.dashboard.domain.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class DashboardOverviewVo {
    /** 采购入库金额（纯销售角色置 null） */
    private BigDecimal purchaseInAmount;
    private BigDecimal salesOutAmount;
    private long totalOnHandQty;
    private long totalReservedQty;
    private long totalAvailableQty;
    private int lowStockCount;

    private long pendingPurchaseApprovalCount;
    private long pendingSalesApprovalCount;
    private long pendingPurchaseReceiptCount;
    private long pendingSalesDeliveryCount;

    private List<String> trendDates;
    /** 纯销售角色置 null */
    private List<BigDecimal> purchaseTrendAmounts;
    private List<BigDecimal> salesTrendAmounts;

    private List<TodoItemVo> todoItems;
    private List<LowStockItemVo> lowStockItems;

    @Data
    public static class TodoItemVo {
        private String orderType; // PURCHASE / SALES
        private Long orderId;
        private String orderNo;
        private Long warehouseId;
        private String warehouseName;
        private String partyName;
        private String status;
        private Integer totalQty;
        private LocalDateTime createTime;
    }

    @Data
    public static class LowStockItemVo {
        private Long warehouseId;
        private String warehouseName;
        private Long skuId;
        private String skuCode;
        private String skuName;
        private Integer onHandQty;
        private Integer reservedQty;
        private Integer availableQty;
        private Integer safetyStock;
        private Integer gapQty;
    }
}
