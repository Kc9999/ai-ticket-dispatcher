package com.zxf.ticketdispatcher.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zxf.ticketdispatcher.dto.response.ActivityLogResponse;
import com.zxf.ticketdispatcher.entity.ActivityLog;
import com.zxf.ticketdispatcher.entity.User;
import com.zxf.ticketdispatcher.mapper.ActivityLogMapper;
import com.zxf.ticketdispatcher.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ActivityLogService {

    private final ActivityLogMapper activityLogMapper;
    private final UserMapper userMapper;

    @Transactional
    public void record(Long ticketId, Long operatorId, String action, String detail) {
        ActivityLog log = new ActivityLog();
        log.setTicketId(ticketId);
        log.setOperatorId(operatorId);
        log.setAction(action);
        log.setDetail(detail);
        activityLogMapper.insert(log);
    }

    public List<ActivityLogResponse> findByTicketId(Long ticketId) {
        List<ActivityLog> logs = activityLogMapper.selectList(
                new LambdaQueryWrapper<ActivityLog>()
                        .eq(ActivityLog::getTicketId, ticketId)
                        .orderByDesc(ActivityLog::getCreatedAt));
        if (logs == null) return List.of();
        return logs.stream().map(l -> {
            ActivityLogResponse r = new ActivityLogResponse();
            r.setId(l.getId());
            r.setTicketId(l.getTicketId());
            r.setOperatorId(l.getOperatorId());
            r.setAction(l.getAction());
            r.setDetail(l.getDetail());
            r.setCreatedAt(l.getCreatedAt());
            if (l.getOperatorId() != null) {
                User op = userMapper.selectById(l.getOperatorId());
                if (op != null) r.setOperatorName(op.getName());
            }
            return r;
        }).toList();
    }
}
