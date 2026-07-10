package com.zxf.ticketdispatcher.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
public class TicketResponse {

        @Schema(description = "工单 ID")
    private Long id;
        @Schema(description = "标题")
    private String title;
        @Schema(description = "描述")
    private String description;
        @Schema(description = "状态: OPEN / IN_PROGRESS / RESOLVED / CLOSED")
    private String status;
        @Schema(description = "优先级: LOW / MEDIUM / HIGH / CRITICAL")
    private String priority;
        @Schema(description = "分类: BUG / FEATURE / TASK / SUPPORT")
    private String category;
        @Schema(description = "提单人")
    private String creatorName;
        @Schema(description = "处理人 ID")
    private Long assigneeId;
        @Schema(description = "处理人姓名（非持久化字段）")
    private String assigneeName;

    @Schema(description = "分配策略: AI_MATCH / LOAD_BALANCE / FALLBACK / MANUAL")
    private String assignmentStrategy;
        @Schema(description = "创建时间")
    private LocalDateTime createdAt;
        @Schema(description = "更新时间")
    private LocalDateTime updatedAt;
}
