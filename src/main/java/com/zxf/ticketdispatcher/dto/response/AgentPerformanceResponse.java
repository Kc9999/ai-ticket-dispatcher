package com.zxf.ticketdispatcher.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

@Getter @Setter
@Schema(description = "客服绩效统计")
public class AgentPerformanceResponse {
    private Long userId;
    private String userName;
    private long totalResolved;
    private long totalClosed;
    private double avgResolutionHours;
    private long openCount;
    private long inProgressCount;
    private double rating;
    private int currentLoad;
    private long bugCount;
    private long featureCount;
    private long taskCount;
    private long supportCount;
}
