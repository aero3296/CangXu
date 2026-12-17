package com.cangxu.sales.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("cx_sales_order")
public class CxSalesOrder {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private String orderNo;
    private Long warehouseId;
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
    private Long updateBy;
    private LocalDateTime updateTime;
}
