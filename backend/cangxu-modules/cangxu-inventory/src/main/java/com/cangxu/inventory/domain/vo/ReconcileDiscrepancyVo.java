package com.cangxu.inventory.domain.vo;

import lombok.Data;

@Data
public class ReconcileDiscrepancyVo {
    private Long inventoryId;
    private Long warehouseId;
    private String warehouseName;
    private Long skuId;
    private String skuCode;
    private String skuName;
    private String issueType;
    private String expectedValue;
    private String actualValue;
    private String detail;
}
