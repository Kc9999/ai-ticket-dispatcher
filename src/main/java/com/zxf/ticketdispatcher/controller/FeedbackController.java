package com.zxf.ticketdispatcher.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.zxf.ticketdispatcher.entity.AssignmentFeedback;
import com.zxf.ticketdispatcher.entity.User;
import com.zxf.ticketdispatcher.mapper.AssignmentFeedbackMapper;
import com.zxf.ticketdispatcher.mapper.UserMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

@Tag(name = "反馈审核", description = "人工纠偏反馈数据查询")
@RestController
@RequestMapping("/api/v1/feedback")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class FeedbackController {

    private final AssignmentFeedbackMapper fbMapper;
    private final UserMapper userMapper;

    @Operation(summary = "反馈列表")
    @GetMapping
    public ResponseEntity<Map<String, Object>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Long ticketId,
            @RequestParam(required = false) Long originalAssigneeId,
            @RequestParam(required = false) Long newAssigneeId) {

        LambdaQueryWrapper<AssignmentFeedback> qw = new LambdaQueryWrapper<>();
        qw.eq(ticketId != null, AssignmentFeedback::getTicketId, ticketId);
        qw.eq(originalAssigneeId != null, AssignmentFeedback::getOriginalAssigneeId, originalAssigneeId);
        qw.eq(newAssigneeId != null, AssignmentFeedback::getNewAssigneeId, newAssigneeId);
        qw.orderByDesc(AssignmentFeedback::getCreatedAt);

        Page<AssignmentFeedback> pg = new Page<>(page, size);
        fbMapper.selectPage(pg, qw);

        var enriched = pg.getRecords().stream().map(fb -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", fb.getId());
            m.put("ticketId", fb.getTicketId());
            m.put("originalAssigneeId", fb.getOriginalAssigneeId());
            m.put("newAssigneeId", fb.getNewAssigneeId());
            m.put("reason", fb.getReason());
            m.put("createdAt", fb.getCreatedAt());
            if (fb.getOriginalAssigneeId() != null) {
                User u = userMapper.selectById(fb.getOriginalAssigneeId());
                if (u != null) m.put("originalAssigneeName", u.getName());
            }
            if (fb.getNewAssigneeId() != null) {
                User u = userMapper.selectById(fb.getNewAssigneeId());
                if (u != null) m.put("newAssigneeName", u.getName());
            }
            return m;
        }).toList();

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("content", enriched);
        resp.put("page", page);
        resp.put("size", size);
        resp.put("totalElements", pg.getTotal());
        return ResponseEntity.ok(resp);
    }
}
