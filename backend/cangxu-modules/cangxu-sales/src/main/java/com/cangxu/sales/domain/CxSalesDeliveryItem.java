package com.cangxu.sales.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

@Data
@TableName("cx_sales_delivery_item")
public class CxSalesDeliveryItem {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long deliveryId;
    private Long salesItemId;
    private Long skuId;
    private String skuCode;
    private String skuName;
    private Integer qty;
    private BigDecimal unitPrice;
    private BigDecimal lineAmount;
}
