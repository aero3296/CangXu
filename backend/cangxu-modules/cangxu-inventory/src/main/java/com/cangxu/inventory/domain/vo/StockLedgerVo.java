package com.cangxu.inventory.domain.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class StockLedgerVo {
    private Long id;
    private Long inventoryId;
    private Long warehouseId;
    private String warehouseName;
    private Long skuId;
    private String skuCode;
    private String skuName;
    private Long balanceVersion;
    private String actionType;
    private String sourceOrderType;
    private Long sourceOrderId;
    private String sourceOrderNo;
    private String sourceDocNo;
    private Long sourceLineId;
    private Integer onHandBefore;
    private Integer onHandDelta;
    private Integer onHandAfter;
    private Integer reservedBefore;
    private Integer reservedDelta;
    private Integer reservedAfter;
    private Long operatorId;
    private String operatorName;
    private String requestKey;
    private LocalDateTime occurredAt;
}
