package com.zxf.ticketdispatcher.service.stats;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zxf.ticketdispatcher.dto.response.StatsOverviewResponse;
import com.zxf.ticketdispatcher.dto.response.StatsOverviewResponse.AgentStatsItem;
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
        log.debug("计算统计概览");
        StatsOverviewResponse resp = new StatsOverviewResponse();

        // 1. 工单总数 & 状态统计
        List<Ticket> allTickets = ticketMapper.selectList(null);
        if (allTickets == null) allTickets = List.of();

        resp.setTotalTickets(allTickets.size());

        Map<String, Long> statusCounts = allTickets.stream()
                .collect(Collectors.groupingBy(
                        t -> t.getStatus() != null ? t.getStatus() : "UNKNOWN",
                        Collectors.counting()));
        resp.setOpenTickets(statusCounts.getOrDefault("OPEN", 0L));
        resp.setInProgressTickets(statusCounts.getOrDefault("IN_PROGRESS", 0L));
        resp.setResolvedTickets(statusCounts.getOrDefault("RESOLVED", 0L));
        resp.setClosedTickets(statusCounts.getOrDefault("CLOSED", 0L));

        resp.setStatusDistribution(statusCounts.entrySet().stream()
                .map(e -> { var i = new StatusCountItem(); i.setStatus(e.getKey()); i.setCount(e.getValue()); return i; })
                .toList());

        // 2. 分配策略统计
        List<AssignmentLog> allLogs = assignmentLogMapper.selectList(null);
        if (allLogs == null) allLogs = List.of();

        long aiMatch = allLogs.stream().filter(l -> "AI_MATCH".equals(l.getStrategy())).count();
        long loadBal = allLogs.stream().filter(l -> "LOAD_BALANCE".equals(l.getStrategy())).count();
        long fallback = allLogs.stream().filter(l -> "FALLBACK".equals(l.getStrategy())).count();
        long manualReassign = allLogs.stream().filter(l -> "MANUAL_REASSIGN".equals(l.getStrategy())).count();
        long manual = allLogs.stream().filter(l -> "MANUAL".equals(l.getStrategy())).count();

        resp.setAiMatchCount(aiMatch);
        resp.setLoadBalanceCount(loadBal);
        resp.setFallbackCount(fallback);
        resp.setManualReassignCount(manualReassign);
        resp.setManualCount(manual);

        long autoAssigned = aiMatch + loadBal + fallback;
        long totalAssigned = autoAssigned + manualReassign;
        resp.setAiAccuracyRate(totalAssigned > 0
                ? Math.round((double) autoAssigned / (autoAssigned + manualReassign) * 10000.0) / 100.0
                : 0.0);

        // 3. 客服负载分布
        List<User> agents = userMapper.selectList(null);
        if (agents == null) agents = List.of();
        resp.setAgentLoadDistribution(agents.stream()
                .filter(u -> u.getRole() != null)
                .map(u -> {
                    var item = new AgentStatsItem();
                    item.setName(u.getName());
                    item.setLoad(u.getCurrentLoad() != null ? u.getCurrentLoad() : 0);
                    item.setCapacity(5);
                    return item;
                })
                .toList());

        // 4. 近 14 天工单创建趋势
        LocalDate today = LocalDate.now();
        LocalDate fourteenDaysAgo = today.minusDays(13);

        Map<String, Long> dailyCounts = new HashMap<>();
        for (int i = 0; i < 14; i++) {
            dailyCounts.put(fourteenDaysAgo.plusDays(i).toString(), 0L);
        }

        LocalDateTime start = fourteenDaysAgo.atStartOfDay();
        LocalDateTime end = today.plusDays(1).atStartOfDay();
        List<Ticket> recentTickets = ticketMapper.selectList(
                new LambdaQueryWrapper<Ticket>()
                        .ge(Ticket::getCreatedAt, start)
                        .lt(Ticket::getCreatedAt, end));

        if (recentTickets != null) {
            recentTickets.forEach(t -> {
                if (t.getCreatedAt() != null) {
                    String date = t.getCreatedAt().toLocalDate().toString();
                    dailyCounts.merge(date, 1L, Long::sum);
                }
            });
        }

        resp.setDailyCreation(dailyCounts.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(e -> { var i = new DailyStatItem(); i.setDate(e.getKey()); i.setCount(e.getValue()); return i; })
                .toList());

        log.debug("统计概览计算完成: total={}, aiAccuracy={}%", resp.getTotalTickets(), resp.getAiAccuracyRate());
        return resp;
    }
}
