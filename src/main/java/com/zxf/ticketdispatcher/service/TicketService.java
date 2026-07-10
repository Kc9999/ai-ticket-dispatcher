package com.zxf.ticketdispatcher.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.OrderItem;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.zxf.ticketdispatcher.dto.request.BatchAssignRequest;
import com.zxf.ticketdispatcher.dto.request.CreateTicketRequest;
import com.zxf.ticketdispatcher.dto.request.UpdateTicketRequest;
import com.zxf.ticketdispatcher.dto.response.PagedResponse;
import com.zxf.ticketdispatcher.dto.response.TicketLogResponse;
import com.zxf.ticketdispatcher.dto.response.TicketResponse;
import com.zxf.ticketdispatcher.entity.Ticket;
import com.zxf.ticketdispatcher.entity.User;
import com.zxf.ticketdispatcher.exception.ResourceNotFoundException;
import com.zxf.ticketdispatcher.mapper.EntityMapper;
import com.zxf.ticketdispatcher.entity.AssignmentLog;
import com.zxf.ticketdispatcher.mapper.AssignmentLogMapper;
import com.zxf.ticketdispatcher.mapper.AssignmentFeedbackMapper;
import com.zxf.ticketdispatcher.entity.AssignmentFeedback;
import com.zxf.ticketdispatcher.dto.request.ReassignRequest;
import com.zxf.ticketdispatcher.mapper.TicketMapper;
import com.zxf.ticketdispatcher.mapper.UserMapper;
import com.zxf.ticketdispatcher.service.ActivityLogService;
import com.zxf.ticketdispatcher.service.ai.AiTicketSuggestion;
import com.zxf.ticketdispatcher.service.ai.TicketAiService;
import com.zxf.ticketdispatcher.service.assignment.AssignmentEngine;
import com.zxf.ticketdispatcher.service.assignment.AssignmentResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class TicketService {

    private final TicketMapper ticketMapper;
    private final UserMapper userMapper;
    private final AssignmentLogMapper assignmentLogMapper;
    private final AssignmentFeedbackMapper assignmentFeedbackMapper;
    private final TicketAiService aiService;
    private final AssignmentEngine assignmentEngine;
    private final ActivityLogService activityLogService;

    private void populateAssigneeName(Ticket ticket) {
        if (ticket != null && ticket.getAssigneeId() != null) {
            User user = userMapper.selectById(ticket.getAssigneeId());
            if (user != null) {
                ticket.setAssigneeName(user.getName());
            }
        }
    }

    private void populateAssignmentStrategy(Ticket ticket) {
        if (ticket == null || ticket.getId() == null) return;
        var wrapper = new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<AssignmentLog>()
                .eq(AssignmentLog::getTicketId, ticket.getId())
                .orderByDesc(AssignmentLog::getCreatedAt)
                .last("LIMIT 1");
        var logEntry = assignmentLogMapper.selectOne(wrapper);
        if (logEntry != null) {
            ticket.setAssignmentStrategy(logEntry.getStrategy());
        }
    }

    @Transactional
    public TicketResponse create(CreateTicketRequest request) {
        log.info("创建工单: title={}, priority={}, category={}, creatorName={}, assigneeId={}",
                request.getTitle(), request.getPriority(), request.getCategory(),
                request.getCreatorName(), request.getAssigneeId());

        // ── 手动指定模式：跳过 AI + 分配引擎 ──
        if (request.getAssigneeId() != null) {
            return createManual(request);
        }

        // ── 自动分配模式 ──
        return createWithAutoAssignment(request);
    }

    /** 手动指定处理人（原有逻辑） */
    private TicketResponse createManual(CreateTicketRequest request) {
        User assignee = userMapper.selectById(request.getAssigneeId());
        if (assignee == null) {
            throw new ResourceNotFoundException("User", request.getAssigneeId());
        }

        Ticket ticket = EntityMapper.toEntity(request);
        ticketMapper.insert(ticket);

        // 更新负载
        assignee.setCurrentLoad(assignee.getCurrentLoad() == null ? 1 : assignee.getCurrentLoad() + 1);
        userMapper.updateById(assignee);

        // 记录分配日志
        AssignmentLog logEntry = new AssignmentLog();
        logEntry.setTicketId(ticket.getId());
        logEntry.setAssigneeId(assignee.getId());
        logEntry.setStrategy("MANUAL");
        logEntry.setReason("手动指定处理人: " + assignee.getName());
        assignmentLogMapper.insert(logEntry);

        populateAssigneeName(ticket);
        populateAssignmentStrategy(ticket);
        activityLogService.record(ticket.getId(), null, "CREATED", "手动创建，分配给 " + assignee.getName());
        log.info("工单创建成功 (手动分配): id={}, assignee={}", ticket.getId(), assignee.getName());
        return EntityMapper.toResponse(ticket);
    }

    /** 自动分配：AI 分析 → 分配引擎 → 事务写入 */
    private TicketResponse createWithAutoAssignment(CreateTicketRequest request) {
        // 1. 构建临时 Ticket 用于 AI 分析
        Ticket tempTicket = EntityMapper.toEntity(request);

        // 2. AI 分析：优先级/分类建议（请求中没有时使用 AI 推荐值）
        AiTicketSuggestion suggestion = aiService.suggest(tempTicket);
        if (request.getPriority() == null) {
            request.setPriority(suggestion.getPriority());
        }
        if (request.getCategory() == null) {
            request.setCategory(suggestion.getCategory());
        }
        log.info("AI 建议: priority={}, category={}, reason={}",
                suggestion.getPriority(), suggestion.getCategory(), suggestion.getReason());

        // 3. 重新构建 Ticket（带上 AI 建议的字段）
        Ticket ticket = EntityMapper.toEntity(request);

        // 4. 获取候选处理人列表（仅拉取一次全量，既给 AI 推荐也供分配引擎用）
        var agents = assignmentEngine.fetchAgents();
        Long aiAssigneeId = null;
        if (agents != null && !agents.isEmpty()) {
            try {
                var aiPick = aiService.suggestAssignee(tempTicket, agents);
                if (aiPick != null) {
                    aiAssigneeId = aiPick.getId();
                    log.info("AI 推荐处理人: id={}, name={}", aiPick.getId(), aiPick.getName());
                }
            } catch (Exception e) {
                log.warn("AI 处理人推荐失败，降级为负载均衡: {}", e.getMessage());
            }
        }

        // 5. 分配引擎执行
        AssignmentResult result = assignmentEngine.assign(agents, aiAssigneeId, request.getCategory());
        if (!result.isSuccess()) {
            log.warn("分配引擎失败，工单不指定处理人");
            // 分配失败时仍然创建工单，但不指定处理人
            ticketMapper.insert(ticket);
            populateAssigneeName(ticket);
        populateAssignmentStrategy(ticket);
            activityLogService.record(ticket.getId(), null, "CREATED", "创建但未分配");
            log.info("工单创建成功 (未分配): id={}", ticket.getId());
            return EntityMapper.toResponse(ticket);
        }

        User assignee = result.getAssignee();
        ticket.setAssigneeId(assignee.getId());

        // 5. 事务内核心写入
        ticketMapper.insert(ticket);

        // 更新处理人负载
        assignee.setCurrentLoad(assignee.getCurrentLoad() == null ? 1 : assignee.getCurrentLoad() + 1);
        userMapper.updateById(assignee);

        // 记录分配日志
        AssignmentLog logEntry = new AssignmentLog();
        logEntry.setTicketId(ticket.getId());
        logEntry.setAssigneeId(assignee.getId());
        logEntry.setStrategy(result.getStrategy());
        logEntry.setReason(result.getReason());
        assignmentLogMapper.insert(logEntry);

        populateAssigneeName(ticket);
        populateAssignmentStrategy(ticket);
        activityLogService.record(ticket.getId(), null, "CREATED", "AI 自动分配，策略 " + result.getStrategy());
        log.info("工单创建成功 (自动分配): id={}, assignee={}, strategy={}",
                ticket.getId(), assignee.getName(), result.getStrategy());
        return EntityMapper.toResponse(ticket);
    }

    public TicketResponse findById(Long id) {
        log.debug("查询工单: id={}", id);
        Ticket ticket = ticketMapper.selectById(id);
        if (ticket == null) {
            log.warn("工单不存在: id={}", id);
            throw new ResourceNotFoundException("Ticket", id);
        }
        populateAssigneeName(ticket);
        populateAssignmentStrategy(ticket);
        return EntityMapper.toResponse(ticket);
    }

    public PagedResponse<TicketResponse> findAll(
            String status, String priority, String category,
            Long assigneeId, String keyword, int pageNum, int size, String sort,
            Long userId, String userRole) {

        log.debug("查询工单列表: status={}, priority={}, category={}, assigneeId={}, keyword={}, page={}, size={}, userId={}, role={}",
                status, priority, category, assigneeId, keyword, pageNum, size, userId, userRole);

        // Build dynamic query
        LambdaQueryWrapper<Ticket> qw = new LambdaQueryWrapper<>();
        qw.eq(status != null && !status.isBlank(), Ticket::getStatus, status);
        qw.eq(priority != null && !priority.isBlank(), Ticket::getPriority, priority);
        qw.eq(category != null && !category.isBlank(), Ticket::getCategory, category);
        qw.eq(assigneeId != null, Ticket::getAssigneeId, assigneeId);
        // 非管理员: 自动限制数据范围（自己的工单 + 未分配工单）
        if (!"ADMIN".equals(userRole)) {
            if (assigneeId == null) {
                qw.and(w -> w.eq(Ticket::getAssigneeId, userId).or().isNull(Ticket::getAssigneeId));
            } else if (!assigneeId.equals(userId)) {
                // 客服试图查询其他客服的工单且未指定自己 → 拒绝
                throw new IllegalArgumentException("只能查看分配给您的工单或无处理人的工单");
            }
        }

        if (keyword != null && !keyword.isBlank()) {
            qw.apply("LOWER(title) LIKE LOWER({0})", "%" + keyword + "%");
        }

        // Build sort
        Page<Ticket> page = new Page<>(pageNum, size, true);
        if (sort != null && !sort.isBlank()) {
            String[] parts = sort.split(",");
            String fieldName = parts[0];
            boolean asc = parts.length > 1 && "asc".equalsIgnoreCase(parts[1]);
            String columnName = fieldName.replaceAll("([a-z])([A-Z])", "$1_$2").toLowerCase();
            page.addOrder(asc ? OrderItem.asc(columnName) : OrderItem.desc(columnName));
        } else {
            page.addOrder(OrderItem.desc("created_at"));
        }

        // Execute query
        Page<Ticket> pageResult = ticketMapper.selectPage(page, qw);
        pageResult.setTotal(ticketMapper.selectCount(qw));

        // Populate assignee names
        pageResult.getRecords().forEach(t -> { populateAssigneeName(t); populateAssignmentStrategy(t); });

        List<TicketResponse> content = pageResult.getRecords().stream()
                .map(EntityMapper::toResponse)
                .toList();

        log.debug("工单列表查询完成: total={}, returned={}", pageResult.getTotal(), content.size());
        return new PagedResponse<>(content, (int) pageResult.getCurrent() - 1,
                (int) pageResult.getSize(), pageResult.getTotal());
    }

    @Transactional
    public TicketResponse update(Long id, UpdateTicketRequest request) {
        log.info("更新工单: id={}, title={}, status={}, assigneeId={}",
                id, request.getTitle(), request.getStatus(), request.getAssigneeId());

        Ticket ticket = ticketMapper.selectById(id);
        if (ticket == null) {
            log.warn("工单不存在，无法更新: id={}", id);
            throw new ResourceNotFoundException("Ticket", id);
        }

        EntityMapper.updateEntity(ticket, request);

        if (request.getAssigneeId() != null) {
            if (userMapper.selectById(request.getAssigneeId()) == null) {
                throw new ResourceNotFoundException("User", request.getAssigneeId());
            }
            ticket.setAssigneeId(request.getAssigneeId());
        } else {
            ticket.setAssigneeId(null);
        }

        ticketMapper.updateById(ticket);
        populateAssigneeName(ticket);
        log.info("工单更新成功: id={}", id);
        return EntityMapper.toResponse(ticket);
    }

    @Transactional
    public TicketResponse transition(Long ticketId, String newStatus, Long userId, String userRole) {
        log.info("状态变更: ticketId={}, newStatus={}, operatorId={}, role={}",
                ticketId, newStatus, userId, userRole);

        Ticket ticket = ticketMapper.selectById(ticketId);
        if (ticket == null) throw new ResourceNotFoundException("Ticket", ticketId);
        String oldStatus = ticket.getStatus();

        // 状态机校验 — 先校验目标状态是合法枚举值
        try {
            com.zxf.ticketdispatcher.enums.TicketStatus.valueOf(newStatus);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("非法的工单状态: " + newStatus);
        }

        if (oldStatus.equals(newStatus)) {
            throw new IllegalArgumentException("工单已是 " + newStatus + " 状态，无需重复变更");
        }

        if ("OPEN".equals(oldStatus)) {
            if (!"IN_PROGRESS".equals(newStatus))
                throw new IllegalArgumentException("OPEN 只能转为 IN_PROGRESS");
        } else if ("IN_PROGRESS".equals(oldStatus)) {
            if (!"RESOLVED".equals(newStatus))
                throw new IllegalArgumentException("IN_PROGRESS 只能转为 RESOLVED");
        } else if ("RESOLVED".equals(oldStatus)) {
            if (!"CLOSED".equals(newStatus))
                throw new IllegalArgumentException("RESOLVED 只能转为 CLOSED");
        } else if ("CLOSED".equals(oldStatus)) {
            throw new IllegalArgumentException("已关闭的工单不能变更状态");
        } else {
            throw new IllegalArgumentException("不可识别的状态变更: " + oldStatus + " -> " + newStatus);
        }

        // 权限校验
        if (!"ADMIN".equals(userRole) && (ticket.getAssigneeId() == null || !userId.equals(ticket.getAssigneeId())))
            throw new IllegalArgumentException("只能操作分配给您的工单");

        ticket.setStatus(newStatus);
        ticketMapper.updateById(ticket);

        // 工单关闭时，释放处理人负载
        if ("CLOSED".equals(newStatus) && ticket.getAssigneeId() != null) {
            User assignee = userMapper.selectById(ticket.getAssigneeId());
            if (assignee != null && assignee.getCurrentLoad() != null && assignee.getCurrentLoad() > 0) {
                assignee.setCurrentLoad(assignee.getCurrentLoad() - 1);
                userMapper.updateById(assignee);
                log.info("工单关闭，释放负载: assigneeId={}, newLoad={}", assignee.getId(), assignee.getCurrentLoad());
            }
        }

        // 记录到 assignment_logs
        AssignmentLog alog = new AssignmentLog();
        alog.setTicketId(ticket.getId());
        alog.setAssigneeId(ticket.getAssigneeId());
        alog.setStrategy("STATUS_CHANGE");
        alog.setReason(oldStatus + " -> " + newStatus);
        assignmentLogMapper.insert(alog);

        populateAssigneeName(ticket);
        populateAssignmentStrategy(ticket);
        activityLogService.record(ticket.getId(), userId, "STATUS_CHANGE", oldStatus + " -> " + newStatus);
        log.info("状态变更完成: id={}, {} -> {}", ticket.getId(), oldStatus, newStatus);
        return EntityMapper.toResponse(ticket);
    }

    public List<TicketLogResponse> getLogs(Long ticketId) {
        log.debug("查询工单日志: ticketId={}", ticketId);
        var wrapper = new LambdaQueryWrapper<AssignmentLog>()
                .eq(AssignmentLog::getTicketId, ticketId)
                .orderByDesc(AssignmentLog::getCreatedAt);
        List<AssignmentLog> logs = assignmentLogMapper.selectList(wrapper);
        if (logs == null) return List.of();

        return logs.stream().map(l -> {
            TicketLogResponse r = new TicketLogResponse();
            r.setId(l.getId());
            r.setStrategy(l.getStrategy());
            r.setReason(l.getReason());
            r.setAssigneeId(l.getAssigneeId());
            r.setCreatedAt(l.getCreatedAt());
            if (l.getAssigneeId() != null) {
                User u = userMapper.selectById(l.getAssigneeId());
                if (u != null) r.setAssigneeName(u.getName());
            }
            return r;
        }).toList();
    }

    @Transactional
    public void delete(Long id) {
        log.info("删除工单: id={}", id);
        if (ticketMapper.selectById(id) == null) {
            log.warn("工单不存在，无法删除: id={}", id);
            throw new ResourceNotFoundException("Ticket", id);
        }
        ticketMapper.deleteById(id);
        log.info("工单删除成功: id={}", id);
    }

    /**
     * 人工纠偏：重新分配工单处理人，并记录反馈数据。
     * 更新负载（原处理人-1，新处理人+1），记录 assignment_log + assignment_feedback。
     */
    @Transactional
    public TicketResponse reassign(Long ticketId, ReassignRequest request) {
        log.info("人工纠偏: ticketId={}, newAssigneeId={}, reason={}",
                ticketId, request.getNewAssigneeId(), request.getReason());

        Ticket ticket = ticketMapper.selectById(ticketId);
        if (ticket == null) {
            throw new ResourceNotFoundException("Ticket", ticketId);
        }

        Long originalAssigneeId = ticket.getAssigneeId();

        // 校验新处理人
        User newAssignee = userMapper.selectById(request.getNewAssigneeId());
        if (newAssignee == null) {
            throw new ResourceNotFoundException("User", request.getNewAssigneeId());
        }

        // 更新工单
        ticket.setAssigneeId(newAssignee.getId());
        ticketMapper.updateById(ticket);

        // 更新负载
        if (originalAssigneeId != null) {
            User originalUser = userMapper.selectById(originalAssigneeId);
            if (originalUser != null && originalUser.getCurrentLoad() != null && originalUser.getCurrentLoad() > 0) {
                originalUser.setCurrentLoad(originalUser.getCurrentLoad() - 1);
                userMapper.updateById(originalUser);
                log.debug("原处理人负载-1: id={}, newLoad={}", originalUser.getId(), originalUser.getCurrentLoad());
            }
        }
        newAssignee.setCurrentLoad(newAssignee.getCurrentLoad() == null ? 1 : newAssignee.getCurrentLoad() + 1);
        userMapper.updateById(newAssignee);
        log.debug("新处理人负载+1: id={}, newLoad={}", newAssignee.getId(), newAssignee.getCurrentLoad());

        // 记录分配日志
        AssignmentLog logEntry = new AssignmentLog();
        logEntry.setTicketId(ticket.getId());
        logEntry.setAssigneeId(newAssignee.getId());
        logEntry.setStrategy("MANUAL_REASSIGN");
        logEntry.setReason("人工纠偏: " + request.getReason());
        assignmentLogMapper.insert(logEntry);

        // 记录反馈
        AssignmentFeedback feedback = new AssignmentFeedback();
        feedback.setTicketId(ticket.getId());
        feedback.setOriginalAssigneeId(originalAssigneeId);
        feedback.setNewAssigneeId(newAssignee.getId());
        feedback.setReason(request.getReason());
        assignmentFeedbackMapper.insert(feedback);

        // 刷新内存数据并返回
        populateAssigneeName(ticket);
        ticket.setAssigneeName(newAssignee.getName());
        ticket.setAssignmentStrategy("MANUAL_REASSIGN");
        activityLogService.record(ticketId, null, "REASSIGN", "从 " + originalAssigneeId + " 转移到 " + newAssignee.getId());
        log.info("人工纠偏完成: ticketId={}, from={}, to={}, reason={}",
                ticketId, originalAssigneeId, newAssignee.getId(), request.getReason());
        return EntityMapper.toResponse(ticket);
    }

/**
     * 批量分配 — ADMIN 将一个或多个工单统一分配。
     */
    @Transactional
    public void batchAssign(BatchAssignRequest request) {
        User assignee = userMapper.selectById(request.getAssigneeId());
        if (assignee == null) throw new ResourceNotFoundException("User", request.getAssigneeId());

        for (Long ticketId : request.getTicketIds()) {
            Ticket ticket = ticketMapper.selectById(ticketId);
            if (ticket == null) {
                log.warn("批量分配跳过不存在的工单: id={}", ticketId);
                continue;
            }
            ticket.setAssigneeId(assignee.getId());
            ticketMapper.updateById(ticket);
            activityLogService.record(ticketId, null, "BATCH_ASSIGN", "批量分配给 " + assignee.getName());
        }
        log.info("批量分配完成: tickets={}, assignee={}", request.getTicketIds(), assignee.getName());
    }
}
