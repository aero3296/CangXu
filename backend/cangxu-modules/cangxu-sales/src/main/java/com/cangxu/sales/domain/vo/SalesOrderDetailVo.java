package com.cangxu.sales.domain.vo;

import com.cangxu.sales.domain.CxSalesItem;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class SalesOrderDetailVo {
    private Long id;
    private String orderNo;
    private Long warehouseId;
    private String warehouseName;
    private Long customerId;
    private String customerName;
    private String status;
    private Integer totalQty;
    private BigDecimal totalAmount;
    private String remark;
    private String rejectReason;
    private Long submitBy;
    private LocalDateTime submitTime;
    private Long approveBy;
    private LocalDateTime approveTime;
    private Long deliverBy;
    private LocalDateTime deliverTime;
    private Long cancelBy;
    private LocalDateTime cancelTime;
    private Long createBy;
    private LocalDateTime createTime;
    private List<CxSalesItem> items;
    private SalesDeliveryDetailVo delivery;
}
