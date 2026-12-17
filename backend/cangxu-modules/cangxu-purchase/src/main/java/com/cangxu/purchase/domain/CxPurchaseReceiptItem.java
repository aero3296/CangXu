package com.cangxu.purchase.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

@Data
@TableName("cx_purchase_receipt_item")
public class CxPurchaseReceiptItem {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long receiptId;
    private Long purchaseItemId;
    private Long skuId;
    private String skuCode;
    private String skuName;
    private Integer qty;
    private BigDecimal unitPrice;
    private BigDecimal lineAmount;
}
