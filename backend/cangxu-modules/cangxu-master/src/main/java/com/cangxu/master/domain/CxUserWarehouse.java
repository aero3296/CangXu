package com.cangxu.master.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("cx_user_warehouse")
public class CxUserWarehouse {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long userId;
    private Long warehouseId;
    private Long createBy;
    private LocalDateTime createTime;
}
