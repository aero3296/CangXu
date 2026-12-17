package com.cangxu.master.domain.vo;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class SkuVo {
    private Long id;
    private Long productId;
    private String productCode;
    private String productName;
    private String skuCode;
    private String skuName;
    private String specText;
    /** 仅非纯销售角色可见；销售员查询时后端置为 null */
    private BigDecimal purchasePrice;
    private BigDecimal salePrice;
    private Integer safetyStock;
    private String status;
}
