package com.cangxu.purchase.domain.bo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class PurchaseOrderSaveBo {
    private Long id;

    @NotNull(message = "入库仓库不能为空")
    private Long warehouseId;

    @NotNull(message = "供应商不能为空")
    private Long supplierId;

    private String remark;

    @Valid
    @NotEmpty(message = "采购明细不能为空")
    private List<ItemBo> items;

    @Data
    public static class ItemBo {
        @NotNull(message = "SKU不能为空")
        private Long skuId;

        @NotNull(message = "数量不能为空")
        @Min(value = 1, message = "采购数量必须为正整数")
        private Integer qty;

        @NotNull(message = "采购单价不能为空")
        @DecimalMin(value = "0.00", message = "采购单价不能为负")
        private BigDecimal unitPrice;
    }
}
