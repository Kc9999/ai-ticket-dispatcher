package com.zxf.ticketdispatcher.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.Map;

@RestController
public class RootController {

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
