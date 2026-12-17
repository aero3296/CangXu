package com.cangxu.master.domain.bo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class PartySaveBo {
    private Long id;

    @NotBlank(message = "编码不能为空")
    @Size(max = 64, message = "编码长度不能超过64")
    private String code;

    @NotBlank(message = "名称不能为空")
    @Size(max = 200, message = "名称长度不能超过200")
    private String name;

    private String contact;
    private String phone;
    private String address;
    private String status = "0";
    private String remark;
}
