package com.cangxu.master.domain.bo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class WarehouseSaveBo {
    private Long id;

    @NotBlank(message = "仓库编码不能为空")
    @Size(max = 64, message = "仓库编码长度不能超过64")
    private String code;

    @NotBlank(message = "仓库名称不能为空")
    @Size(max = 128, message = "仓库名称长度不能超过128")
    private String name;

    private String address;
    private String contact;
    private String phone;
    private String status = "0";
    private String remark;
}
