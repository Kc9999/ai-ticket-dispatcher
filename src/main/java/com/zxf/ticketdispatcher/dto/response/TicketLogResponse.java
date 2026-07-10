package com.zxf.ticketdispatcher.dto.response;

import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Getter @Setter
public class TicketLogResponse {
    private Long id;
    private String strategy;
    private String reason;
    private Long assigneeId;
    private String assigneeName;
    private LocalDateTime createdAt;
}
