package com.cangxu.master.domain.bo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class ProductSaveBo {
    private Long id;

    @NotBlank(message = "商品编码不能为空")
    @Size(max = 64, message = "商品编码长度不能超过64")
    private String code;

    @NotBlank(message = "商品名称不能为空")
    @Size(max = 200, message = "商品名称长度不能超过200")
    private String name;

    @NotNull(message = "商品分类不能为空")
    private Long categoryId;

    private String brand;
    private String unit = "件";
    private String status = "0";
    private String remark;

    @Valid
    @NotEmpty(message = "至少需要维护一个 SKU")
    private List<SkuItemBo> skus;

    @Data
    public static class SkuItemBo {
        private Long id;

        @NotBlank(message = "SKU编码不能为空")
        @Size(max = 64, message = "SKU编码长度不能超过64")
        private String skuCode;

        @NotBlank(message = "SKU名称不能为空")
        @Size(max = 200, message = "SKU名称长度不能超过200")
        private String skuName;

        private String specText;

        @NotNull(message = "参考采购价不能为空")
        @DecimalMin(value = "0.00", message = "采购价不能为负")
        private BigDecimal purchasePrice;

        @NotNull(message = "参考销售价不能为空")
        @DecimalMin(value = "0.00", message = "销售价不能为负")
        private BigDecimal salePrice;

        @NotNull(message = "安全库存不能为空")
        @Min(value = 0, message = "安全库存不能为负")
        private Integer safetyStock = 0;

        private String status = "0";
    }
}
