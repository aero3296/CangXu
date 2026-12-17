package com.cangxu.purchase.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("cx_purchase_receipt")
public class CxPurchaseReceipt {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private String receiptNo;
    private Long purchaseOrderId;
    private String purchaseOrderNo;
    private Long warehouseId;
    private Long supplierId;
    private Integer totalQty;
    private BigDecimal totalAmount;
    private Long operatorId;
    private String operatorName;
    private LocalDateTime receiveTime;
    private LocalDateTime createTime;
}
