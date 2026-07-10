package com.zxf.ticketdispatcher.dto.request;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import java.util.List;

@Getter @Setter
public class BatchAssignRequest {
    @NotEmpty private List<Long> ticketIds;
    @NotNull  private Long assigneeId;
    private String reason;
}
