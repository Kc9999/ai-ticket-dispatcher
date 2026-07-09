package com.zxf.ticketdispatcher.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.Map;

@Tag(name = "根路径", description = "服务信息、API 索引")
@RestController
public class RootController {

    @Operation(summary = "API 信息", description = "返回服务名称、版本号、可用端点列表")
    @ApiResponse(responseCode = "200", description = "服务信息",
        content = @Content(schema = @Schema(implementation = Object.class)))
    @GetMapping("/")
    public ResponseEntity<Map<String, Object>> root() {
        return ResponseEntity.ok(Map.of(
                "service", "AI Ticket Dispatcher",
                "version", "0.2-SNAPSHOT",
                "timestamp", LocalDateTime.now().toString(),
                "endpoints", Map.of(
                        "users", "/api/v1/users",
                        "tickets", "/api/v1/tickets"
                )
        ));
    }
}
