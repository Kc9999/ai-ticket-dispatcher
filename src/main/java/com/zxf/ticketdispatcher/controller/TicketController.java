package com.zxf.ticketdispatcher.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.Authentication;

import com.zxf.ticketdispatcher.dto.request.BatchAssignRequest;
import com.zxf.ticketdispatcher.dto.request.CreateTicketRequest;
import com.zxf.ticketdispatcher.dto.request.ReassignRequest;
import com.zxf.ticketdispatcher.dto.request.StatusTransitionRequest;
import com.zxf.ticketdispatcher.dto.request.UpdateTicketRequest;
import com.zxf.ticketdispatcher.dto.response.PagedResponse;
import com.zxf.ticketdispatcher.dto.response.TicketLogResponse;
import com.zxf.ticketdispatcher.dto.response.TicketResponse;
import com.zxf.ticketdispatcher.service.TicketService;
import java.util.List;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Tag(name = "工单管理", description = "工单 CRUD、分页筛选、模糊搜索 API")
@RestController
@RequestMapping("/api/v1/tickets")
@RequiredArgsConstructor
public class TicketController {

    private final TicketService ticketService;

    @Operation(summary = "创建工单", description = "提交新工单，可选指定处理人")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "创建成功"),
        @ApiResponse(responseCode = "400", description = "参数校验失败"),
        @ApiResponse(responseCode = "404", description = "指定处理人不存在")
    })
    @PostMapping
    public ResponseEntity<TicketResponse> create(@Valid @RequestBody CreateTicketRequest request) {
        TicketResponse response = ticketService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Operation(summary = "分页筛选工单", description = "支持按状态、优先级、分类、处理人、关键词筛选，支持自定义排序")
    @ApiResponse(responseCode = "200", description = "查询成功")
    @GetMapping
    public ResponseEntity<PagedResponse<TicketResponse>> list(
            Authentication auth,
            @Parameter(description = "工单状态: OPEN / IN_PROGRESS / RESOLVED / CLOSED") @RequestParam(required = false) String status,
            @Parameter(description = "优先级: LOW / MEDIUM / HIGH / CRITICAL") @RequestParam(required = false) String priority,
            @Parameter(description = "分类: BUG / FEATURE / TASK / SUPPORT") @RequestParam(required = false) String category,
            @Parameter(description = "处理人 ID") @RequestParam(required = false) Long assigneeId,
            @Parameter(description = "标题关键词（大小写不敏感模糊搜索）") @RequestParam(required = false) String keyword,
            @Parameter(description = "页码，从 0 开始") @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "每页条数") @RequestParam(defaultValue = "20") int size,
            @Parameter(description = "排序: field,asc|desc（如 createdAt,desc）") @RequestParam(defaultValue = "createdAt,desc") String sort) {

        Long userId = (Long) auth.getPrincipal();
        String role = auth.getAuthorities().stream().findFirst()
                .map(a -> a.getAuthority().replace("ROLE_", "")).orElse("AGENT");

        PagedResponse<TicketResponse> response = ticketService.findAll(
                status, priority, category, assigneeId, keyword, page, size, sort, userId, role);
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "查询单个工单", description = "按 ID 获取工单详情，含处理人姓名")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "查询成功"),
        @ApiResponse(responseCode = "404", description = "工单不存在")
    })
    @GetMapping("/{id}")
    public ResponseEntity<TicketResponse> getById(@PathVariable Long id) {
        TicketResponse response = ticketService.findById(id);
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "更新工单", description = "修改工单字段，可重新分配处理人")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "更新成功"),
        @ApiResponse(responseCode = "400", description = "参数校验失败"),
        @ApiResponse(responseCode = "404", description = "工单或处理人不存在")
    })
    @PutMapping("/{id}")
    public ResponseEntity<TicketResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody UpdateTicketRequest request) {
        TicketResponse response = ticketService.update(id, request);
        return ResponseEntity.ok(response);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "人工纠偏", description = "重新分配工单处理人，记录反馈数据")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "纠偏成功"),
        @ApiResponse(responseCode = "404", description = "工单或处理人不存在")
    })
    @PutMapping("/{id}/reassign")
    public ResponseEntity<TicketResponse> reassign(
            @PathVariable Long id,
            @Valid @RequestBody ReassignRequest request) {
        TicketResponse response = ticketService.reassign(id, request);
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "变更工单状态", description = "流转: OPEN -> IN_PROGRESS -> RESOLVED -> CLOSED")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "状态变更成功"),
        @ApiResponse(responseCode = "400", description = "非法状态变更"),
        @ApiResponse(responseCode = "403", description = "无权限操作")
    })
    @PutMapping("/{id}/status")
    public ResponseEntity<TicketResponse> transition(
            @PathVariable Long id,
            @Valid @RequestBody StatusTransitionRequest request,
            Authentication auth) {
        Long userId = (Long) auth.getPrincipal();
        String role = auth.getAuthorities().stream().findFirst()
                .map(a -> a.getAuthority().replace("ROLE_", "")).orElse("AGENT");
        return ResponseEntity.ok(ticketService.transition(id, request.getStatus(), userId, role));
    }

    @Operation(summary = "工单操作日志", description = "返回工单的状态变更、分配等历史记录")
    @GetMapping("/{id}/logs")
    public ResponseEntity<List<TicketLogResponse>> logs(@PathVariable Long id) {
        return ResponseEntity.ok(ticketService.getLogs(id));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "批量分配", description = "一次将多个工单分配给同一处理人")
    @PutMapping("/batch-assign")
    public ResponseEntity<Void> batchAssign(@Valid @RequestBody BatchAssignRequest request) {
        ticketService.batchAssign(request);
        return ResponseEntity.ok().build();
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "删除工单")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "删除成功"),
        @ApiResponse(responseCode = "404", description = "工单不存在")
    })
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        ticketService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
