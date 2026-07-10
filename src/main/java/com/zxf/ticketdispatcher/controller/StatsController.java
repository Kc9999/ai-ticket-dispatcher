package com.zxf.ticketdispatcher.controller;

import com.zxf.ticketdispatcher.dto.response.AgentPerformanceResponse;
import com.zxf.ticketdispatcher.dto.response.StatsOverviewResponse;
import java.util.List;
import com.zxf.ticketdispatcher.service.stats.StatsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "数据统计", description = "AI 分配准确率、处理人负载、工单趋势等统计指标")
@RestController
@RequestMapping("/api/v1/stats")
@RequiredArgsConstructor
public class StatsController {

    private final StatsService statsService;

    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "统计概览", description = "返回 AI 分配准确率、负载分布、每日创建趋势、状态分布")
    @GetMapping("/overview")
    public ResponseEntity<StatsOverviewResponse> overview() {
        return ResponseEntity.ok(statsService.getOverview());
    }


    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "客服绩效统计")
    @GetMapping("/agents")
    public ResponseEntity<List<AgentPerformanceResponse>> agentPerformance() {
        return ResponseEntity.ok(statsService.getAgentPerformance());
    }
}
