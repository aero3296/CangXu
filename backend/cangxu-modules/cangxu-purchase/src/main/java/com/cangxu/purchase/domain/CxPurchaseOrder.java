package com.cangxu.purchase.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("cx_purchase_order")
public class CxPurchaseOrder {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private String orderNo;
    private Long warehouseId;
    private Long supplierId;
    private String supplierName;
    private String status;
    private Integer totalQty;
    private BigDecimal totalAmount;
    private String remark;
    private String rejectReason;
    private Long submitBy;
    private LocalDateTime submitTime;
    private Long approveBy;
    private LocalDateTime approveTime;
    private Long receiveBy;
    private LocalDateTime receiveTime;
    private Long cancelBy;
    private LocalDateTime cancelTime;
    private Long createBy;
    private LocalDateTime createTime;
    private Long updateBy;
    private LocalDateTime updateTime;
}
