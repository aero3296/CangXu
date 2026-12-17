package com.cangxu.core.idempotency;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("cx_idempotency")
public class CxIdempotency {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long operatorId;
    private String action;
    private String requestKey;
    private String requestHash;
    private Long warehouseId;
    private String resourceType;
    private Long resourceId;
    private String responseJson;
    private LocalDateTime createTime;
}
