package com.cangxu.purchase.domain.vo;

import com.cangxu.purchase.domain.CxPurchaseReceiptItem;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class PurchaseReceiptDetailVo {
    private Long id;
    private String receiptNo;
    private Long purchaseOrderId;
    private String purchaseOrderNo;
    private Long warehouseId;
    private String warehouseName;
    private Long supplierId;
    private String supplierName;
    private Integer totalQty;
    private BigDecimal totalAmount;
    private Long operatorId;
    private String operatorName;
    private LocalDateTime receiveTime;
    private List<CxPurchaseReceiptItem> items;
}
