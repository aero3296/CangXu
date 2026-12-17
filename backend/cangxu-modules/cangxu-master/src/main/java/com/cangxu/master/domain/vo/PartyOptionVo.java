package com.cangxu.master.domain.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 往来单位下拉轻量化选项视图（仅暴露 ID、编码、名称）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PartyOptionVo {
    private Long id;
    private String code;
    private String name;
}
