package com.cangxu.master.domain.bo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CategorySaveBo {
    private Long id;

    @NotBlank(message = "分类编码不能为空")
    @Size(max = 64, message = "分类编码长度不能超过64")
    private String code;

    @NotBlank(message = "分类名称不能为空")
    @Size(max = 128, message = "分类名称长度不能超过128")
    private String name;

    private Long parentId = 0L;
    private Integer sortOrder = 0;
    private String status = "0";
    private String remark;
}
