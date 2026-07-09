package com.zxf.ticketdispatcher.dto.request;

import jakarta.validation.constraints.NotBlank;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UpdateTicketRequest {

    @NotBlank(message = "工单标题不能为空")
        @Schema(description = "工单标题", requiredMode = Schema.RequiredMode.REQUIRED)
    private String title;

        @Schema(description = "工单描述")
    private String description;

        @Schema(description = "状态")
    private String status;

        @Schema(description = "优先级")
    private String priority;

        @Schema(description = "分类")
    private String category;

    @NotBlank(message = "提单人不能为空")
        @Schema(description = "提单人", requiredMode = Schema.RequiredMode.REQUIRED)
    private String creatorName;

        @Schema(description = "处理人 ID（null 清除分配）")
    private Long assigneeId;
}
