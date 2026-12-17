package com.cangxu.sales.domain.vo;

import com.cangxu.sales.domain.CxSalesDeliveryItem;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class SalesDeliveryDetailVo {
    private Long id;
    private String deliveryNo;
    private Long salesOrderId;
    private String salesOrderNo;
    private Long warehouseId;
    private String warehouseName;
    private Long customerId;
    private String customerName;
    private Integer totalQty;
    private BigDecimal totalAmount;
    private Long operatorId;
    private String operatorName;
    private LocalDateTime deliverTime;
    private List<CxSalesDeliveryItem> items;
}
