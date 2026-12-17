package com.cangxu.sales.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

@Data
@TableName("cx_sales_item")
public class CxSalesItem {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long orderId;
    private Integer lineNo;
    private Long skuId;
    private String skuCode;
    private String skuName;
    private String specText;
    private Integer qty;
    private BigDecimal unitPrice;
    private BigDecimal lineAmount;
}
