package com.zxf.ticketdispatcher.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UpdateTicketRequest {

    @NotBlank(message = "工单标题不能为空")
    private String title;

    private String description;

    private String status;

    private String priority;

    private String category;

    @NotBlank(message = "提单人不能为空")
    private String creatorName;

    private Long assigneeId;
}
