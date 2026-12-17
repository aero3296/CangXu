package com.cangxu.core.web;

import cn.dev33.satoken.annotation.SaIgnore;
import org.dromara.common.core.domain.R;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 仓序平台基础状态接口
 */
@SaIgnore
@RestController
@RequestMapping("/cangxu")
public class CangXuHealthController {

    /**
     * 返回仓序后端模块就绪信息
     */
    @GetMapping("/health")
    public R<Map<String, Object>> health() {
        return R.ok(Map.of(
            "product", "仓序（CangXu）企业进销存管理平台",
            "version", "1.0.0",
            "status", "UP"
        ));
    }
}
