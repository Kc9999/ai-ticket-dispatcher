package com.zxf.ticketdispatcher.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Getter @Setter
@Schema(description = "工单操作日志")
public class ActivityLogResponse {
    private Long id;
    private Long ticketId;
    private Long operatorId;
    private String operatorName;
    private String action;
    private String detail;
    private LocalDateTime createdAt;
}
