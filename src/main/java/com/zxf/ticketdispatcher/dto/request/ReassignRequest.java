package com.zxf.ticketdispatcher.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ReassignRequest {

    @NotNull(message = "新处理人 ID 不能为空")
    private Long newAssigneeId;

    @NotBlank(message = "纠正原因不能为空")
    private String reason;
}
