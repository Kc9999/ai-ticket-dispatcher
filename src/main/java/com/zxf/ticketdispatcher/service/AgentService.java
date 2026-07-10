
package com.zxf.ticketdispatcher.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zxf.ticketdispatcher.dto.response.AgentStatsResponse;
import com.zxf.ticketdispatcher.entity.Ticket;
import com.zxf.ticketdispatcher.entity.User;
import com.zxf.ticketdispatcher.exception.ResourceNotFoundException;
import com.zxf.ticketdispatcher.mapper.TicketMapper;
import com.zxf.ticketdispatcher.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class AgentService {

    private final TicketMapper ticketMapper;
    private final UserMapper userMapper;

    /**
     * 获取当前客服的个人工作台统计数据。
     * 包含负载、评分、各状态工单计数、近 7 天新增分配。
     */
    public AgentStatsResponse getMyStats(Long userId) {
        log.debug("查询客服个人统计: userId={}", userId);

        User agent = userMapper.selectById(userId);
        if (agent == null) {
            throw new ResourceNotFoundException("User", userId);
        }

        AgentStatsResponse resp = new AgentStatsResponse();
        resp.setUserId(agent.getId());
        resp.setUserName(agent.getName());
        resp.setCurrentLoad(agent.getCurrentLoad() == null ? 0 : agent.getCurrentLoad());
        resp.setRating(agent.getRating() == null ? 5.0 : agent.getRating().doubleValue());
        resp.setOverloaded(resp.getCurrentLoad() >= 5);

        // 按状态统计工单数
        LambdaQueryWrapper<Ticket> baseQw = new LambdaQueryWrapper<Ticket>()
                .eq(Ticket::getAssigneeId, userId);

        resp.setTotalAssigned(ticketMapper.selectCount(
                new LambdaQueryWrapper<Ticket>().eq(Ticket::getAssigneeId, userId)));
        resp.setOpenCount(ticketMapper.selectCount(
                new LambdaQueryWrapper<Ticket>().eq(Ticket::getAssigneeId, userId).eq(Ticket::getStatus, "OPEN")));
        resp.setInProgressCount(ticketMapper.selectCount(
                new LambdaQueryWrapper<Ticket>().eq(Ticket::getAssigneeId, userId).eq(Ticket::getStatus, "IN_PROGRESS")));
        resp.setResolvedCount(ticketMapper.selectCount(
                new LambdaQueryWrapper<Ticket>().eq(Ticket::getAssigneeId, userId).eq(Ticket::getStatus, "RESOLVED")));
        resp.setClosedCount(ticketMapper.selectCount(
                new LambdaQueryWrapper<Ticket>().eq(Ticket::getAssigneeId, userId).eq(Ticket::getStatus, "CLOSED")));

        // 近 7 天新分配工单数
        LocalDateTime sevenDaysAgo = LocalDateTime.now().minusDays(7);
        resp.setRecentAssigned(ticketMapper.selectCount(
                new LambdaQueryWrapper<Ticket>()
                        .eq(Ticket::getAssigneeId, userId)
                        .ge(Ticket::getCreatedAt, sevenDaysAgo)));

        log.debug("客服统计完成: userId={}, load={}, open={}, inProgress={}",
                userId, resp.getCurrentLoad(), resp.getOpenCount(), resp.getInProgressCount());
        return resp;
    }
}
