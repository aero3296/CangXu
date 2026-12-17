package com.cangxu.master.domain.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class ProductDetailVo {
    private Long id;
    private String code;
    private String name;
    private Long categoryId;
    private String categoryName;
    private String brand;
    private String unit;
    private String status;
    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private List<SkuVo> skus;
}
