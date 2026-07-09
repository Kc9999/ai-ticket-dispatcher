package com.zxf.ticketdispatcher.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.OrderItem;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.zxf.ticketdispatcher.dto.request.CreateTicketRequest;
import com.zxf.ticketdispatcher.dto.request.UpdateTicketRequest;
import com.zxf.ticketdispatcher.dto.response.PagedResponse;
import com.zxf.ticketdispatcher.dto.response.TicketResponse;
import com.zxf.ticketdispatcher.entity.Ticket;
import com.zxf.ticketdispatcher.entity.User;
import com.zxf.ticketdispatcher.exception.ResourceNotFoundException;
import com.zxf.ticketdispatcher.mapper.EntityMapper;
import com.zxf.ticketdispatcher.mapper.TicketMapper;
import com.zxf.ticketdispatcher.mapper.UserMapper;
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

    private void populateAssigneeName(Ticket ticket) {
        if (ticket != null && ticket.getAssigneeId() != null) {
            User user = userMapper.selectById(ticket.getAssigneeId());
            if (user != null) {
                ticket.setAssigneeName(user.getName());
            }
        }
    }

    @Transactional
    public TicketResponse create(CreateTicketRequest request) {
        log.info("创建工单: title={}, priority={}, category={}, creatorName={}, assigneeId={}",
                request.getTitle(), request.getPriority(), request.getCategory(),
                request.getCreatorName(), request.getAssigneeId());

        Ticket ticket = EntityMapper.toEntity(request);

        if (request.getAssigneeId() != null) {
            if (userMapper.selectById(request.getAssigneeId()) == null) {
                throw new ResourceNotFoundException("User", request.getAssigneeId());
            }
        }

        ticketMapper.insert(ticket);
        populateAssigneeName(ticket);
        log.info("工单创建成功: id={}", ticket.getId());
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
        return EntityMapper.toResponse(ticket);
    }

    public PagedResponse<TicketResponse> findAll(
            String status, String priority, String category,
            Long assigneeId, String keyword, int pageNum, int size, String sort) {

        log.debug("查询工单列表: status={}, priority={}, category={}, assigneeId={}, keyword={}, page={}, size={}",
                status, priority, category, assigneeId, keyword, pageNum, size);

        // Build dynamic query
        LambdaQueryWrapper<Ticket> qw = new LambdaQueryWrapper<>();
        qw.eq(status != null && !status.isBlank(), Ticket::getStatus, status);
        qw.eq(priority != null && !priority.isBlank(), Ticket::getPriority, priority);
        qw.eq(category != null && !category.isBlank(), Ticket::getCategory, category);
        qw.eq(assigneeId != null, Ticket::getAssigneeId, assigneeId);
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
        pageResult.getRecords().forEach(this::populateAssigneeName);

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
    public void delete(Long id) {
        log.info("删除工单: id={}", id);
        if (ticketMapper.selectById(id) == null) {
            log.warn("工单不存在，无法删除: id={}", id);
            throw new ResourceNotFoundException("Ticket", id);
        }
        ticketMapper.deleteById(id);
        log.info("工单删除成功: id={}", id);
    }
}
