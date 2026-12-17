package com.cangxu.inventory.domain.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class StockReservationVo {
    private Long id;
    private Long inventoryId;
    private Long warehouseId;
    private String warehouseName;
    private Long skuId;
    private String skuCode;
    private String skuName;
    private Long salesOrderId;
    private Long salesItemId;
    private Integer reservedQty;
    private String status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
