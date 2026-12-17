package com.cangxu.inventory.domain.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class InventoryStockVo {
    private Long id;
    private Long warehouseId;
    private String warehouseCode;
    private String warehouseName;
    private Long productId;
    private String productName;
    private Long skuId;
    private String skuCode;
    private String skuName;
    private String specText;
    private Integer onHandQty;
    private Integer reservedQty;
    private Integer availableQty;
    private Integer safetyStock;
    private Boolean lowStock;
    private Long balanceVersion;
    private LocalDateTime updateTime;
}
