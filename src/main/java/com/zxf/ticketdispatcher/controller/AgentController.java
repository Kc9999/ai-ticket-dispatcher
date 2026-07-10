
package com.zxf.ticketdispatcher.controller;

import com.zxf.ticketdispatcher.dto.response.AgentStatsResponse;
import com.zxf.ticketdispatcher.service.AgentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@Tag(name = "客服工作台", description = "当前客服的个人统计与查询")
@RestController
@RequestMapping("/api/v1/agents")
@RequiredArgsConstructor
public class AgentController {

    private final AgentService agentService;

    @Operation(summary = "个人工作台统计", description = "返回当前客服的负载、评分、各状态工单计数、近 7 天新增数")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "查询成功"),
        @ApiResponse(responseCode = "404", description = "用户不存在")
    })
    @GetMapping("/me/stats")
    public ResponseEntity<AgentStatsResponse> getMyStats(Authentication auth) {
        Long userId = (Long) auth.getPrincipal();
        return ResponseEntity.ok(agentService.getMyStats(userId));
    }
}
