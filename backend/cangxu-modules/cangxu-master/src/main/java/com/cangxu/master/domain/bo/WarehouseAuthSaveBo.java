package com.cangxu.master.domain.bo;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class WarehouseAuthSaveBo {
    @NotNull(message = "用户ID不能为空")
    private Long userId;

    @NotNull(message = "仓库ID列表不能为空")
    private List<Long> warehouseIds;
}
