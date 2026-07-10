package com.zxf.ticketdispatcher.dto.response;

import lombok.Getter;
import lombok.Setter;
import java.util.List;
import java.util.Map;

@Getter
@Setter
public class StatsOverviewResponse {
    private long totalTickets;
    private long openTickets;
    private long inProgressTickets;
    private long resolvedTickets;
    private long closedTickets;

    // AI 分配统计
    private long aiMatchCount;
    private long loadBalanceCount;
    private long fallbackCount;
    private long manualReassignCount;
    private long manualCount;

    /** AI 分配准确率 */
    private double aiAccuracyRate;

    /** 各客服负载分布 */
    private List<AgentStatsItem> agentLoadDistribution;

    /** 每日工单创建趋势（最近 14 天） */
    private List<DailyStatItem> dailyCreation;

    /** 工单状态分布 */
    private List<StatusCountItem> statusDistribution;

    @Getter @Setter
    public static class AgentStatsItem {
        private String name;
        private int load;
        private int capacity;
    }

    @Getter @Setter
    public static class DailyStatItem {
        private String date;
        private long count;
    }

    @Getter @Setter
    public static class StatusCountItem {
        private String status;
        private long count;
    }
}
