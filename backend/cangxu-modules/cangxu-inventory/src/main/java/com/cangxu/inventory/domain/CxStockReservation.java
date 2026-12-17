package com.cangxu.inventory.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("cx_stock_reservation")
public class CxStockReservation {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long inventoryId;
    private Long warehouseId;
    private Long skuId;
    private Long salesOrderId;
    private Long salesItemId;
    private Integer reservedQty;
    private String status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
