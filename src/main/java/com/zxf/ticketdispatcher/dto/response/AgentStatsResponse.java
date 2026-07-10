
package com.zxf.ticketdispatcher.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(description = "客服个人工作台统计数据")
public class AgentStatsResponse {

    @Schema(description = "客服ID")
    private Long userId;

    @Schema(description = "客服姓名")
    private String userName;

    @Schema(description = "当前负载（待处理工单数）")
    private int currentLoad;

    @Schema(description = "好评率 (0.00 ~ 5.00)")
    private double rating;

    @Schema(description = "是否满载（负载 >= 5）")
    private boolean overloaded;

    @Schema(description = "全部分配工单数")
    private long totalAssigned;

    @Schema(description = "OPEN 状态工单数")
    private long openCount;

    @Schema(description = "IN_PROGRESS 状态工单数")
    private long inProgressCount;

    @Schema(description = "RESOLVED 状态工单数")
    private long resolvedCount;

    @Schema(description = "CLOSED 状态工单数")
    private long closedCount;

    @Schema(description = "近 7 天新分配工单数")
    private long recentAssigned;
}
