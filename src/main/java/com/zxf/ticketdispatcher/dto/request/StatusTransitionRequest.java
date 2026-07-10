package com.zxf.ticketdispatcher.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter @Setter
public class StatusTransitionRequest {
    @NotBlank(message = "目标状态不能为空")
    private String status;
}
