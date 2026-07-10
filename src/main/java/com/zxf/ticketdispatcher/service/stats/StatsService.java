package com.zxf.ticketdispatcher.service.stats;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.zxf.ticketdispatcher.dto.response.StatsOverviewResponse;
import com.zxf.ticketdispatcher.dto.response.AgentPerformanceResponse;
import com.zxf.ticketdispatcher.dto.response.StatsOverviewResponse.AgentStatsItem;
import com.zxf.ticketdispatcher.dto.response.AgentPerformanceResponse;
import com.zxf.ticketdispatcher.dto.response.StatsOverviewResponse.DailyStatItem;
import com.zxf.ticketdispatcher.dto.response.StatsOverviewResponse.StatusCountItem;
import com.zxf.ticketdispatcher.entity.Ticket;
import com.zxf.ticketdispatcher.entity.User;
import com.zxf.ticketdispatcher.entity.AssignmentLog;
import com.zxf.ticketdispatcher.mapper.TicketMapper;
import com.zxf.ticketdispatcher.mapper.UserMapper;
import com.zxf.ticketdispatcher.mapper.AssignmentLogMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class StatsService {

    private final TicketMapper ticketMapper;
    private final UserMapper userMapper;
    private final AssignmentLogMapper assignmentLogMapper;

    public StatsOverviewResponse getOverview() {
        log.debug("计算统计概览（SQL聚合）");
        StatsOverviewResponse resp = new StatsOverviewResponse();

        // 1. 工单总数 & 状态分布（单个聚合查询）
        resp.setTotalTickets(ticketMapper.selectCount(null));

        List<Map<String, Object>> statusRows = ticketMapper.selectMaps(
                new QueryWrapper<Ticket>()
                        .select("status, COUNT(*) as count")
                        .groupBy("status"));
        Map<String, Long> statusCounts = new HashMap<>();
        for (Map<String, Object> row : statusRows) {
            if (row != null) {
                statusCounts.put(String.valueOf(row.get("status")), row.get("count") instanceof Number ? ((Number) row.get("count")).longValue() : 0);
            }
        }
        resp.setOpenTickets(statusCounts.getOrDefault("OPEN", 0L));
        resp.setInProgressTickets(statusCounts.getOrDefault("IN_PROGRESS", 0L));
        resp.setResolvedTickets(statusCounts.getOrDefault("RESOLVED", 0L));
        resp.setClosedTickets(statusCounts.getOrDefault("CLOSED", 0L));
        resp.setStatusDistribution(statusCounts.entrySet().stream()
                .map(e -> { var i = new StatusCountItem(); i.setStatus(e.getKey()); i.setCount(e.getValue()); return i; })
                .toList());

        // 2. 分配策略统计（单个聚合查询，替代全表扫描+stream）
        List<Map<String, Object>> strategyRows = assignmentLogMapper.selectMaps(
                new QueryWrapper<AssignmentLog>()
                        .select("strategy, COUNT(*) as count")
                        .groupBy("strategy"));
        long aiMatch = 0, loadBal = 0, fallback = 0, manualReassign = 0, manual = 0;
        for (Map<String, Object> row : strategyRows) {
            if (row == null) continue;
            String s = String.valueOf(row.get("strategy"));
            long c = row.get("count") instanceof Number ? ((Number) row.get("count")).longValue() : 0;
            switch (s) {
                case "AI_MATCH": aiMatch = c; break;
                case "LOAD_BALANCE": loadBal = c; break;
                case "FALLBACK": fallback = c; break;
                case "MANUAL_REASSIGN": manualReassign = c; break;
                case "MANUAL": manual = c; break;
            }
        }
        resp.setAiMatchCount(aiMatch);
        resp.setLoadBalanceCount(loadBal);
        resp.setFallbackCount(fallback);
        resp.setManualReassignCount(manualReassign);
        resp.setManualCount(manual);

        long autoAssigned = aiMatch + loadBal + fallback;
        resp.setAiAccuracyRate(autoAssigned + manualReassign > 0
                ? Math.round((double) autoAssigned / (autoAssigned + manualReassign) * 10000.0) / 100.0
                : 0.0);

        // 3. 客服负载分布（全表 is ok，user 数很少）
        List<User> agents = userMapper.selectList(null);
        if (agents == null) agents = List.of();
        resp.setAgentLoadDistribution(agents.stream()
                .filter(u -> u.getRole() != null && !"ADMIN".equals(u.getRole()))
                .map(u -> {
                    var item = new AgentStatsItem();
                    item.setName(u.getName());
                    item.setLoad(u.getCurrentLoad() != null ? u.getCurrentLoad() : 0);
                    item.setCapacity(5);
                    return item;
                })
                .toList());

        // 4. 近 14 天趋势（日期聚合查询，仅日期索引扫描）
        LocalDate today = LocalDate.now();
        LocalDate fourteenDaysAgo = today.minusDays(13);
        List<Map<String, Object>> dailyRows = ticketMapper.selectMaps(
                new QueryWrapper<Ticket>()
                        .select("DATE(created_at) as day, COUNT(*) as count")
                        .ge("created_at", fourteenDaysAgo.atStartOfDay())
                        .lt("created_at", today.plusDays(1).atStartOfDay())
                        .groupBy("day")
                        .orderByAsc("day"));

        Map<String, Long> dailyMap = new HashMap<>();
        for (int i = 0; i < 14; i++) {
            dailyMap.put(fourteenDaysAgo.plusDays(i).toString(), 0L);
        }
        for (Map<String, Object> row : dailyRows) {
            if (row != null) {
                String day = String.valueOf(row.get("day"));
                long c = row.get("count") instanceof Number ? ((Number) row.get("count")).longValue() : 0;
                dailyMap.merge(day, c, Long::sum);
            }
        }
        resp.setDailyCreation(dailyMap.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(e -> { var i = new DailyStatItem(); i.setDate(e.getKey()); i.setCount(e.getValue()); return i; })
                .toList());

        log.debug("统计概览计算完成: total={}, aiAccuracy={}%", resp.getTotalTickets(), resp.getAiAccuracyRate());
        return resp;
    }


    public List<AgentPerformanceResponse> getAgentPerformance() {
        List<User> agents = userMapper.selectList(null);
        if (agents == null) agents = List.of();

        return agents.stream()
                .filter(u -> u.getRole() != null && (u.getRole().equals("AGENT") || u.getRole().equals("ADMIN")))
                .map(u -> {
                    AgentPerformanceResponse r = new AgentPerformanceResponse();
                    r.setUserId(u.getId());
                    r.setUserName(u.getName());
                    r.setCurrentLoad(u.getCurrentLoad() == null ? 0 : u.getCurrentLoad());
                    r.setRating(u.getRating() == null ? 5.0 : u.getRating());

                    // resolved + closed count
                    r.setTotalResolved(ticketMapper.selectCount(
                            new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Ticket>()
                                    .eq(Ticket::getAssigneeId, u.getId()).eq(Ticket::getStatus, "RESOLVED")));
                    r.setTotalClosed(ticketMapper.selectCount(
                            new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Ticket>()
                                    .eq(Ticket::getAssigneeId, u.getId()).eq(Ticket::getStatus, "CLOSED")));
                    r.setOpenCount(ticketMapper.selectCount(
                            new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Ticket>()
                                    .eq(Ticket::getAssigneeId, u.getId()).eq(Ticket::getStatus, "OPEN")));
                    r.setInProgressCount(ticketMapper.selectCount(
                            new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Ticket>()
                                    .eq(Ticket::getAssigneeId, u.getId()).eq(Ticket::getStatus, "IN_PROGRESS")));

                    // category breakdown
                    r.setBugCount(ticketMapper.selectCount(
                            new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Ticket>()
                                    .eq(Ticket::getAssigneeId, u.getId()).eq(Ticket::getCategory, "BUG")));
                    r.setFeatureCount(ticketMapper.selectCount(
                            new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Ticket>()
                                    .eq(Ticket::getAssigneeId, u.getId()).eq(Ticket::getCategory, "FEATURE")));
                    r.setTaskCount(ticketMapper.selectCount(
                            new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Ticket>()
                                    .eq(Ticket::getAssigneeId, u.getId()).eq(Ticket::getCategory, "TASK")));
                    r.setSupportCount(ticketMapper.selectCount(
                            new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Ticket>()
                                    .eq(Ticket::getAssigneeId, u.getId()).eq(Ticket::getCategory, "SUPPORT")));

                    r.setAvgResolutionHours(0); // simplified, would need timestamps from logs
                    return r;
                })
                .toList();
    }
}

