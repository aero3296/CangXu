package com.cangxu.inventory.domain.cmd;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class PurchaseReceiptStockCmd {
    private Long orderId;
    private String orderNo;
    private String receiptNo;
    private Long warehouseId;
    private Long operatorId;
    private String operatorName;
    private String requestKey;
    private LocalDateTime occurredAt;
    private List<Item> items;

    @Data
    public static class Item {
        private Long purchaseItemId;
        private Long skuId;
        private Integer qty;
    }
}
