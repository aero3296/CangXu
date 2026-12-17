package com.cangxu.sales.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("cx_sales_delivery")
public class CxSalesDelivery {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private String deliveryNo;
    private Long salesOrderId;
    private String salesOrderNo;
    private Long warehouseId;
    private Long customerId;
    private Integer totalQty;
    private BigDecimal totalAmount;
    private Long operatorId;
    private String operatorName;
    private LocalDateTime deliverTime;
    private LocalDateTime createTime;
}
