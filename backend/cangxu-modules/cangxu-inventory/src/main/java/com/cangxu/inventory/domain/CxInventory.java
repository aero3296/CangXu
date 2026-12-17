package com.cangxu.inventory.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("cx_inventory")
public class CxInventory {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long warehouseId;
    private Long skuId;
    private Integer onHandQty;
    private Integer reservedQty;
    private Long balanceVersion;
    private LocalDateTime updateTime;
}
