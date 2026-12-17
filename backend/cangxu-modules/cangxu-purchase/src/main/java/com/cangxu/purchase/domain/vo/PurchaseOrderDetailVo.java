package com.cangxu.purchase.domain.vo;

import com.cangxu.purchase.domain.CxPurchaseItem;
import com.cangxu.purchase.domain.CxPurchaseReceiptItem;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class PurchaseOrderDetailVo {
    private Long id;
    private String orderNo;
    private Long warehouseId;
    private String warehouseName;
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
    private List<CxPurchaseItem> items;
    private PurchaseReceiptDetailVo receipt;
}
