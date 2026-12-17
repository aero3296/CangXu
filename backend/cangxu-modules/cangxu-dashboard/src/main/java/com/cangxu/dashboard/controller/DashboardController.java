package com.cangxu.dashboard.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.cangxu.dashboard.domain.vo.DashboardOverviewVo;
import com.cangxu.dashboard.service.DashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@Tag(name = "工作台与经营统计")
@RestController
@RequestMapping("/cangxu/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboardService;

    @Operation(summary = "查询工作台概览（强制按时间、授权仓库及角色过滤）")
    @SaCheckPermission("cx:dashboard:view")
    @GetMapping("/overview")
    public R<DashboardOverviewVo> overview(
        @RequestParam(required = false) Long warehouseId,
        @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate startDate,
        @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate endDate) {
        return R.ok(dashboardService.overview(warehouseId, startDate, endDate));
    }
}
