package com.zxf.ticketdispatcher.controller;

import com.zxf.ticketdispatcher.dto.response.ActivityLogResponse;
import com.zxf.ticketdispatcher.service.ActivityLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "操作日志", description = "工单全生命周期操作审计")
@RestController
@RequestMapping("/api/v1/activity-logs")
@RequiredArgsConstructor
public class ActivityLogController {

    private final ActivityLogService activityLogService;

    @Operation(summary = "工单操作日志")
    @GetMapping("/{ticketId}")
    public ResponseEntity<List<ActivityLogResponse>> getByTicketId(@PathVariable Long ticketId) {
        return ResponseEntity.ok(activityLogService.findByTicketId(ticketId));
    }
}
