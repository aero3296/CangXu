package com.cangxu.inventory.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("cx_stock_ledger")
public class CxStockLedger {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long inventoryId;
    private Long warehouseId;
    private Long skuId;
    private Long balanceVersion;
    private String actionType;
    private String sourceOrderType;
    private Long sourceOrderId;
    private String sourceOrderNo;
    private String sourceDocNo;
    private Long sourceLineId;
    private Integer onHandBefore;
    private Integer onHandDelta;
    private Integer onHandAfter;
    private Integer reservedBefore;
    private Integer reservedDelta;
    private Integer reservedAfter;
    private Long operatorId;
    private String operatorName;
    private String requestKey;
    private LocalDateTime occurredAt;
}
