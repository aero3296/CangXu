package com.cangxu.master.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("cx_sku")
public class CxSku {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long productId;
    private String skuCode;
    private String skuName;
    private String specText;
    private BigDecimal purchasePrice;
    private BigDecimal salePrice;
    private Integer safetyStock;
    private String status;
    private Long createBy;
    private LocalDateTime createTime;
    private Long updateBy;
    private LocalDateTime updateTime;
}
