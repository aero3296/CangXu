package com.cangxu.inventory.domain.cmd;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class SalesStockCmd {
    private Long orderId;
    private String orderNo;
    private String deliveryNo;
    private Long warehouseId;
    private Long operatorId;
    private String operatorName;
    private String requestKey;
    private LocalDateTime occurredAt;
    private List<Item> items;

    @Data
    public static class Item {
        private Long salesItemId;
        private Long skuId;
        private String skuCode;
        private Integer qty;
    }
}
