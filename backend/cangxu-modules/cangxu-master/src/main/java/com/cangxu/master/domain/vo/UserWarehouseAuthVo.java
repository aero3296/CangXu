package com.cangxu.master.domain.vo;

import lombok.Data;

import java.util.List;

@Data
public class UserWarehouseAuthVo {
    private Long userId;
    private String userName;
    private String nickName;
    private String status;
    private List<Long> warehouseIds;
    private List<String> warehouseNames;
}
