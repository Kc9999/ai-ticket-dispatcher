package com.zxf.ticketdispatcher.service;

import com.baomidou.mybatisplus.core.metadata.OrderItem;
import com.zxf.ticketdispatcher.dto.request.ReassignRequest;
import com.zxf.ticketdispatcher.entity.AssignmentFeedback;
import com.zxf.ticketdispatcher.mapper.AssignmentFeedbackMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.zxf.ticketdispatcher.dto.request.CreateTicketRequest;
import com.zxf.ticketdispatcher.dto.request.UpdateTicketRequest;
import com.zxf.ticketdispatcher.dto.response.PagedResponse;
import com.zxf.ticketdispatcher.dto.response.TicketResponse;
import com.zxf.ticketdispatcher.entity.Ticket;
import com.zxf.ticketdispatcher.entity.User;
import com.zxf.ticketdispatcher.exception.ResourceNotFoundException;
import com.zxf.ticketdispatcher.entity.AssignmentLog;
import com.zxf.ticketdispatcher.mapper.AssignmentLogMapper;
import com.zxf.ticketdispatcher.mapper.TicketMapper;
import com.zxf.ticketdispatcher.mapper.UserMapper;
import com.zxf.ticketdispatcher.service.ActivityLogService;
import com.zxf.ticketdispatcher.service.ai.AiTicketSuggestion;
import com.zxf.ticketdispatcher.service.ai.TicketAiService;
import com.zxf.ticketdispatcher.service.assignment.AssignmentEngine;
import com.zxf.ticketdispatcher.service.assignment.AssignmentResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TicketServiceTest {

    @Mock
    TicketMapper ticketMapper;

    @Mock
    UserMapper userMapper;

    @Mock
    AssignmentLogMapper assignmentLogMapper;

    @Mock
    AssignmentFeedbackMapper assignmentFeedbackMapper;

    @Mock
    TicketAiService aiService;

    @Mock
    AssignmentEngine assignmentEngine;

    @Mock
    ActivityLogService activityLogService;

    @InjectMocks
    TicketService ticketService;

    @Captor
    ArgumentCaptor<Ticket> ticketCaptor;

    private User agent;
    private Ticket existingTicket;
    private CreateTicketRequest createReq;

    @BeforeEach
    void setUp() {
        agent = new User();
        agent.setId(2L);
        agent.setName("李四");
        agent.setEmail("lisi@example.com");
        agent.setRole("AGENT");
        agent.setCurrentLoad(0);
        agent.setRating(5.0);
        agent.setCreatedAt(LocalDateTime.of(2026, 7, 9, 20, 0));
        agent.setUpdatedAt(LocalDateTime.of(2026, 7, 9, 20, 0));

        existingTicket = new Ticket();
        existingTicket.setId(1L);
        existingTicket.setTitle("首页白屏");
        existingTicket.setDescription("Chrome打开全白");
        existingTicket.setStatus("OPEN");
        existingTicket.setPriority("CRITICAL");
        existingTicket.setCategory("BUG");
        existingTicket.setCreatorName("张三");
        existingTicket.setAssigneeId(2L);
        existingTicket.setCreatedAt(LocalDateTime.of(2026, 7, 9, 20, 0));
        existingTicket.setUpdatedAt(LocalDateTime.of(2026, 7, 9, 20, 0));

        createReq = new CreateTicketRequest();
        createReq.setTitle("新增导出功能");
        createReq.setDescription("管理员导出用户CSV");
        createReq.setPriority("MEDIUM");
        createReq.setCategory("FEATURE");
        createReq.setCreatorName("张三");
        createReq.setAssigneeId(null);
    }

    // ──────────────────────────────
    //  create() — 手动指定模式
    // ──────────────────────────────

    @Nested
    @DisplayName("create()")
    class Create {

        @Nested
        @DisplayName("手动指定模式 (assigneeId != null)")
        class Manual {

            @Test
            @DisplayName("手动指定处理人时创建成功，写入负载和日志")
            void withAssignee() {
                createReq.setAssigneeId(2L);
                when(userMapper.selectById(2L)).thenReturn(agent);
                when(ticketMapper.insert(any(Ticket.class))).thenReturn(1);
                when(assignmentLogMapper.insert((AssignmentLog) any())).thenReturn(1);

                TicketResponse resp = ticketService.create(createReq);

                assertThat(resp.getTitle()).isEqualTo("新增导出功能");
                assertThat(resp.getAssigneeId()).isEqualTo(2L);
                assertThat(resp.getAssigneeName()).isEqualTo("李四");
                // 负载更新
                assertThat(agent.getCurrentLoad()).isEqualTo(1);
                verify(userMapper).updateById(agent);
                // 分配日志
                verify(assignmentLogMapper).insert((AssignmentLog) any());
            }

            @Test
            @DisplayName("指定处理人不存在时抛异常")
            void assigneeNotFound() {
                createReq.setAssigneeId(999L);
                when(userMapper.selectById(999L)).thenReturn(null);

                assertThrows(ResourceNotFoundException.class, () -> ticketService.create(createReq));
                verify(ticketMapper, never()).insert(any(Ticket.class));
            }
        }

        @Nested
        @DisplayName("自动分配模式 (assigneeId == null)")
        class Auto {

            @Test
            @DisplayName("AI 建议 + 分配引擎 LOAD_BALANCE 成功")
            void loadBalance() {
                // 清空请求中的 priority/category，让 AI 建议覆盖
                createReq.setPriority(null);
                createReq.setCategory(null);

                // AI 建议
                var suggestion = AiTicketSuggestion.fallback();
                suggestion.setPriority("HIGH");
                suggestion.setCategory("BUG");
                when(aiService.suggest(any(Ticket.class))).thenReturn(suggestion);

                // 候选处理人
                when(assignmentEngine.fetchAgents()).thenReturn(List.of(agent));
                // AI 推荐处理人（无匹配 → null）
                when(aiService.suggestAssignee(any(Ticket.class), anyList())).thenReturn(null);

                // 分配引擎：负载均衡
                var result = AssignmentResult.success(agent, "LOAD_BALANCE", "负载低");
                when(assignmentEngine.assign(anyList(), eq(null), any())).thenReturn(result);

                when(userMapper.selectById(2L)).thenReturn(agent);
                when(userMapper.selectById(2L)).thenReturn(agent);
                when(ticketMapper.insert(any(Ticket.class))).thenReturn(1);
                when(assignmentLogMapper.insert((AssignmentLog) any())).thenReturn(1);

                TicketResponse resp = ticketService.create(createReq);

                assertThat(resp.getAssigneeId()).isEqualTo(2L);
                assertThat(resp.getAssigneeName()).isEqualTo("李四");
                assertThat(resp.getPriority()).isEqualTo("HIGH");
                assertThat(resp.getCategory()).isEqualTo("BUG");
                assertThat(agent.getCurrentLoad()).isEqualTo(1);
                verify(userMapper).updateById(agent);
                verify(assignmentLogMapper).insert((AssignmentLog) any());
            }

            @Test
            @DisplayName("AI 推荐命中 → AI_MATCH 策略")
            void aiMatch() {
                var suggestion = AiTicketSuggestion.fallback();
                when(aiService.suggest(any(Ticket.class))).thenReturn(suggestion);

                when(assignmentEngine.fetchAgents()).thenReturn(List.of(agent));
                var aiPick = new com.zxf.ticketdispatcher.dto.response.UserResponse();
                aiPick.setId(2L);
                aiPick.setName("李四");
                when(aiService.suggestAssignee(any(Ticket.class), anyList())).thenReturn(aiPick);

                var result = AssignmentResult.success(agent, "AI_MATCH", "AI 推荐");
                when(assignmentEngine.assign(anyList(), eq(2L), any())).thenReturn(result);

                when(userMapper.selectById(2L)).thenReturn(agent);
                when(userMapper.selectById(2L)).thenReturn(agent);
                when(ticketMapper.insert(any(Ticket.class))).thenReturn(1);
                when(assignmentLogMapper.insert((AssignmentLog) any())).thenReturn(1);

                TicketResponse resp = ticketService.create(createReq);

                assertThat(resp.getAssigneeId()).isEqualTo(2L);
                assertThat(resp.getAssigneeName()).isEqualTo("李四");
                verify(assignmentLogMapper).insert((AssignmentLog) any());
            }

            @Test
            @DisplayName("分配引擎失败时仍创建工单（无处理人）")
            void allocationFailed() {
                var suggestion = AiTicketSuggestion.fallback();
                when(aiService.suggest(any(Ticket.class))).thenReturn(suggestion);
                when(assignmentEngine.fetchAgents()).thenReturn(List.of());
                when(assignmentEngine.assign(anyList(), any(), any())).thenReturn(
                        AssignmentResult.fallback("无可用"));

                when(ticketMapper.insert(any(Ticket.class))).thenReturn(1);

                TicketResponse resp = ticketService.create(createReq);

                assertThat(resp.getAssigneeId()).isNull();
                verify(ticketMapper).insert(any(Ticket.class));
                verify(assignmentLogMapper, never()).insert((AssignmentLog) any());
            }
        }
    }

    // ──────────────────────────────
    //  findById()
    // ──────────────────────────────

    @Nested
    @DisplayName("findById()")
    class FindById {

        @Test
        @DisplayName("存在时返回工单")
        void found() {
            when(ticketMapper.selectById(1L)).thenReturn(existingTicket);
            when(userMapper.selectById(2L)).thenReturn(agent);

            TicketResponse resp = ticketService.findById(1L);

            assertThat(resp.getId()).isEqualTo(1L);
            assertThat(resp.getAssigneeName()).isEqualTo("李四");
            assertThat(resp.getTitle()).isEqualTo("首页白屏");
        }

        @Test
        @DisplayName("不存在时抛异常")
        void notFound() {
            when(ticketMapper.selectById(999L)).thenReturn(null);

            assertThrows(ResourceNotFoundException.class, () -> ticketService.findById(999L));
        }
    }

    // ──────────────────────────────
    //  findAll()
    // ──────────────────────────────

    @Nested
    @DisplayName("findAll()")
    class FindAll {

        @Test
        @DisplayName("无筛选条件时分页返回")
        void noFilter() {
            Page<Ticket> page = new Page<>(0, 20);
            page.setRecords(List.of(existingTicket));
            page.setTotal(1);

            when(ticketMapper.selectPage(any(Page.class), any())).thenReturn(page);
            when(ticketMapper.selectCount(any())).thenReturn(1L);
            when(userMapper.selectById(2L)).thenReturn(agent);

            PagedResponse<TicketResponse> result = ticketService.findAll(
                    null, null, null, null, null, 0, 20, "createdAt,desc", 1L, "ADMIN");

            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getTotalElements()).isEqualTo(1);
            assertThat(result.getPage()).isEqualTo(0);

            TicketResponse r = result.getContent().getFirst();
            assertThat(r.getAssigneeName()).isEqualTo("李四");
        }

        @Test
        @DisplayName("按关键词筛选")
        void keywordFilter() {
            when(ticketMapper.selectPage(any(Page.class), any())).thenReturn(new Page<>(0, 20));
            when(ticketMapper.selectCount(any())).thenReturn(0L);

            PagedResponse<TicketResponse> result = ticketService.findAll(
                    null, null, null, null, "白屏", 0, 20, null, 1L, "ADMIN");

            assertThat(result.getContent()).isEmpty();
            assertThat(result.getTotalElements()).isZero();
            verify(ticketMapper).selectCount(any());
        }

        @Test
        @DisplayName("AGENT 无筛选时只能看自己的工单 + 未分配")
        void agentDataScope() {
            Page<Ticket> page = new Page<>(0, 20);
            page.setRecords(List.of(existingTicket));
            page.setTotal(1);
            when(ticketMapper.selectPage(any(Page.class), any())).thenReturn(page);
            when(ticketMapper.selectCount(any())).thenReturn(1L);
            when(userMapper.selectById(2L)).thenReturn(agent);

            PagedResponse<TicketResponse> result = ticketService.findAll(
                    null, null, null, null, null, 0, 20, "createdAt,desc", 2L, "AGENT");

            assertThat(result.getContent()).hasSize(1);
            verify(ticketMapper).selectCount(any());
        }

        @Test
        @DisplayName("AGENT 试图查其他客服的工单 → 拒绝")
        void agentCannotQueryOther() {
            assertThrows(IllegalArgumentException.class, () ->
                ticketService.findAll(
                        null, null, null, 3L, null, 0, 20, "createdAt,desc", 2L, "AGENT"));

            verify(ticketMapper, never()).selectPage(any(Page.class), any());
        }
    }

    // ──────────────────────────────
    //  update()
    // ──────────────────────────────

    @Nested
    @DisplayName("update()")
    class Update {

        @Test
        @DisplayName("更新成功")
        void success() {
            Long ticketId = 1L;
            when(ticketMapper.selectById(ticketId)).thenReturn(existingTicket);
            when(ticketMapper.updateById(any(Ticket.class))).thenReturn(1);
            when(userMapper.selectById(2L)).thenReturn(agent);

            UpdateTicketRequest req = new UpdateTicketRequest();
            req.setTitle("首页白屏-已修复");
            req.setStatus("RESOLVED");
            req.setPriority("CRITICAL");
            req.setCategory("BUG");
            req.setCreatorName("张三");
            req.setAssigneeId(2L);

            TicketResponse resp = ticketService.update(ticketId, req);

            assertThat(resp.getStatus()).isEqualTo("RESOLVED");
            assertThat(resp.getAssigneeName()).isEqualTo("李四");
            verify(ticketMapper).updateById(any(Ticket.class));
        }

        @Test
        @DisplayName("工单不存在时抛异常")
        void notFound() {
            when(ticketMapper.selectById(999L)).thenReturn(null);

            UpdateTicketRequest req = new UpdateTicketRequest();
            req.setTitle("x");
            req.setCreatorName("x");
            req.setAssigneeId(null);

            assertThrows(ResourceNotFoundException.class, () -> ticketService.update(999L, req));
            verify(ticketMapper, never()).updateById(any(Ticket.class));
        }
    }

    // ──────────────────────────────
    //  delete()
    // ──────────────────────────────

    @Nested
    @DisplayName("delete()")
    class Delete {

        @Test
        @DisplayName("删除成功")
        void success() {
            when(ticketMapper.selectById(1L)).thenReturn(existingTicket);

            ticketService.delete(1L);

            verify(ticketMapper).deleteById(1L);
        }

        @Test
        @DisplayName("不存在时抛异常")
        void notFound() {
            when(ticketMapper.selectById(999L)).thenReturn(null);

            assertThrows(ResourceNotFoundException.class, () -> ticketService.delete(999L));
            verify(ticketMapper, never()).deleteById(anyLong());
        }
    }

    // ──────────────────────────────────────────────────────
    //  transition() — 状态流转
    // ──────────────────────────────────────────────────────

    @Nested
    @DisplayName("transition()")
    class Transition {

        @Test
        @DisplayName("OPEN → IN_PROGRESS 正常流转（客服操作自己的工单）")
        void fromOpenToInProgress() {
            when(ticketMapper.selectById(1L)).thenReturn(existingTicket);
            when(ticketMapper.updateById(any(Ticket.class))).thenReturn(1);
            when(assignmentLogMapper.insert(any(AssignmentLog.class))).thenReturn(1);
            when(userMapper.selectById(2L)).thenReturn(agent);

            TicketResponse resp = ticketService.transition(1L, "IN_PROGRESS", 2L, "AGENT");

            assertThat(resp.getStatus()).isEqualTo("IN_PROGRESS");
            verify(ticketMapper).updateById(ticketCaptor.capture());
            assertThat(ticketCaptor.getValue().getStatus()).isEqualTo("IN_PROGRESS");

            // 验证日志记录
            ArgumentCaptor<AssignmentLog> logCaptor = ArgumentCaptor.forClass(AssignmentLog.class);
            verify(assignmentLogMapper).insert(logCaptor.capture());
            assertThat(logCaptor.getValue().getStrategy()).isEqualTo("STATUS_CHANGE");
            assertThat(logCaptor.getValue().getReason()).isEqualTo("OPEN -> IN_PROGRESS");
        }

        @Test
        @DisplayName("IN_PROGRESS → RESOLVED 正常流转")
        void fromInProgressToResolved() {
            existingTicket.setStatus("IN_PROGRESS");
            when(ticketMapper.selectById(1L)).thenReturn(existingTicket);
            when(ticketMapper.updateById(any(Ticket.class))).thenReturn(1);
            when(assignmentLogMapper.insert(any(AssignmentLog.class))).thenReturn(1);
            when(userMapper.selectById(2L)).thenReturn(agent);

            TicketResponse resp = ticketService.transition(1L, "RESOLVED", 2L, "AGENT");

            assertThat(resp.getStatus()).isEqualTo("RESOLVED");
            verify(assignmentLogMapper).insert(any(AssignmentLog.class));
        }

        @Test
        @DisplayName("RESOLVED → CLOSED 正常流转，释放处理人负载")
        void fromResolvedToClosed() {
            existingTicket.setStatus("RESOLVED");
            agent.setCurrentLoad(3);  // 初始负载 3
            when(ticketMapper.selectById(1L)).thenReturn(existingTicket);
            when(ticketMapper.updateById(any(Ticket.class))).thenReturn(1);
            when(assignmentLogMapper.insert(any(AssignmentLog.class))).thenReturn(1);
            when(userMapper.selectById(2L)).thenReturn(agent);

            TicketResponse resp = ticketService.transition(1L, "CLOSED", 2L, "AGENT");

            assertThat(resp.getStatus()).isEqualTo("CLOSED");
            // 验证负载 -1
            assertThat(agent.getCurrentLoad()).isEqualTo(2);
            verify(userMapper, atLeastOnce()).updateById(agent);
            verify(assignmentLogMapper).insert(any(AssignmentLog.class));
        }

        @Test
        @DisplayName("管理员可操作任意工单")
        void adminCanOperateAnyTicket() {
            when(ticketMapper.selectById(1L)).thenReturn(existingTicket);
            when(ticketMapper.updateById(any(Ticket.class))).thenReturn(1);
            when(assignmentLogMapper.insert(any(AssignmentLog.class))).thenReturn(1);
            when(userMapper.selectById(2L)).thenReturn(agent);

            // 管理员不是该工单的处理人，但 role=ADMIN 可以操作
            TicketResponse resp = ticketService.transition(1L, "IN_PROGRESS", 999L, "ADMIN");

            assertThat(resp.getStatus()).isEqualTo("IN_PROGRESS");
        }

        @Test
        @DisplayName("客服操作非自己的工单 → 拒绝")
        void agentCannotOperateOtherTicket() {
            when(ticketMapper.selectById(1L)).thenReturn(existingTicket);
            // 客服 user 3 不是处理人 (assigneeId=2)

            assertThrows(IllegalArgumentException.class, () ->
                ticketService.transition(1L, "IN_PROGRESS", 3L, "AGENT"));

            verify(ticketMapper, never()).updateById(any(Ticket.class));
            verify(assignmentLogMapper, never()).insert(any(AssignmentLog.class));
        }

        @Test
        @DisplayName("OPEN 直接跳到 RESOLVED → 拒绝")
        void skipStateNotAllowed() {
            when(ticketMapper.selectById(1L)).thenReturn(existingTicket);

            assertThrows(IllegalArgumentException.class, () ->
                ticketService.transition(1L, "RESOLVED", 2L, "AGENT"));

            verify(ticketMapper, never()).updateById(any(Ticket.class));
        }

        @Test
        @DisplayName("CLOSED 不能变更 → 拒绝")
        void closedCannotTransition() {
            existingTicket.setStatus("CLOSED");
            when(ticketMapper.selectById(1L)).thenReturn(existingTicket);

            assertThrows(IllegalArgumentException.class, () ->
                ticketService.transition(1L, "IN_PROGRESS", 2L, "AGENT"));

            verify(ticketMapper, never()).updateById(any(Ticket.class));
        }

        @Test
        @DisplayName("非法状态值 → 拒绝")
        void invalidStatusValue() {
            when(ticketMapper.selectById(1L)).thenReturn(existingTicket);

            assertThrows(IllegalArgumentException.class, () ->
                ticketService.transition(1L, "DELETED", 2L, "AGENT"));

            verify(ticketMapper, never()).updateById(any(Ticket.class));
        }

        @Test
        @DisplayName("相同状态 → 拒绝")
        void sameStatusRejected() {
            when(ticketMapper.selectById(1L)).thenReturn(existingTicket);

            assertThrows(IllegalArgumentException.class, () ->
                ticketService.transition(1L, "OPEN", 2L, "AGENT"));

            verify(ticketMapper, never()).updateById(any(Ticket.class));
        }

        @Test
        @DisplayName("工单不存在 → 抛异常")
        void ticketNotFound() {
            when(ticketMapper.selectById(999L)).thenReturn(null);

            assertThrows(ResourceNotFoundException.class, () ->
                ticketService.transition(999L, "IN_PROGRESS", 2L, "AGENT"));
        }
    }

    // ──────────────────────────────────────────────────────
    //  getLogs() — 工单操作日志
    // ──────────────────────────────────────────────────────

    @Nested
    @DisplayName("getLogs()")
    class GetLogs {

        @Test
        @DisplayName("返回工单的操作日志列表")
        void returnsLogs() {
            AssignmentLog log1 = new AssignmentLog();
            log1.setId(1L);
            log1.setTicketId(1L);
            log1.setAssigneeId(2L);
            log1.setStrategy("AI_MATCH");
            log1.setReason("AI 推荐处理人");
            log1.setCreatedAt(LocalDateTime.of(2026, 7, 9, 20, 0));

            AssignmentLog log2 = new AssignmentLog();
            log2.setId(2L);
            log2.setTicketId(1L);
            log2.setAssigneeId(2L);
            log2.setStrategy("STATUS_CHANGE");
            log2.setReason("OPEN -> IN_PROGRESS");
            log2.setCreatedAt(LocalDateTime.of(2026, 7, 9, 21, 0));

            when(assignmentLogMapper.selectList(any())).thenReturn(List.of(log2, log1));
            when(userMapper.selectById(2L)).thenReturn(agent);

            var logs = ticketService.getLogs(1L);

            assertThat(logs).hasSize(2);
            assertThat(logs).extracting("strategy", "reason")
                .containsExactly(
                    tuple("STATUS_CHANGE", "OPEN -> IN_PROGRESS"),
                    tuple("AI_MATCH", "AI 推荐处理人")
                );
            assertThat(logs).extracting("assigneeName").containsOnly("李四");
        }

        @Test
        @DisplayName("无日志时返回空列表")
        void returnsEmptyList() {
            when(assignmentLogMapper.selectList(any())).thenReturn(null);

            var logs = ticketService.getLogs(1L);
            assertThat(logs).isEmpty();

            // 也覆盖 selectList 返回空列表的情况
            when(assignmentLogMapper.selectList(any())).thenReturn(List.of());
            assertThat(ticketService.getLogs(1L)).isEmpty();
        }
    }


    // ──────────────────────────────
    //  reassign() — 人工纠偏
    // ──────────────────────────────

    @Nested
    @DisplayName("reassign()")
    class Reassign {

        @Test
        @DisplayName("成功纠偏：更新工单、负载和反馈")
        void success() {
            Long ticketId = 1L;
            Long newAssigneeId = 3L;
            User newAgent = new User();
            newAgent.setId(3L);
            newAgent.setName("王五");
            newAgent.setRole("AGENT");
            newAgent.setCurrentLoad(0);
            newAgent.setRating(4.5);

            // 已有工单关联着李四 (agent.id=2)
            when(ticketMapper.selectById(ticketId)).thenReturn(existingTicket);
            when(userMapper.selectById(2L)).thenReturn(agent);   // 原处理人
            when(userMapper.selectById(3L)).thenReturn(newAgent); // 新处理人
            when(assignmentLogMapper.insert(any(AssignmentLog.class))).thenReturn(1);
            when(assignmentFeedbackMapper.insert((AssignmentFeedback) any())).thenReturn(1);

            ReassignRequest req = new ReassignRequest();
            req.setNewAssigneeId(3L);
            req.setReason("领域不匹配，指定前端工程师");

            TicketResponse resp = ticketService.reassign(ticketId, req);

            assertThat(resp.getAssigneeId()).isEqualTo(3L);
            assertThat(resp.getAssigneeName()).isEqualTo("王五");
            // 原负载 0 -> -1 无效所以不变
            // 新负载 0 + 1 = 1

            // 验证反馈记录
            verify(assignmentFeedbackMapper).insert(any(AssignmentFeedback.class));
            // 原负载为 0（不大于 0），不会 -1
            // 但新处理人会 +1
            verify(userMapper, times(1)).updateById(newAgent);
        }

        @Test
        @DisplayName("工单不存在时抛异常")
        void ticketNotFound() {
            when(ticketMapper.selectById(999L)).thenReturn(null);

            ReassignRequest req = new ReassignRequest();
            req.setNewAssigneeId(2L);
            req.setReason("测试");

            assertThrows(ResourceNotFoundException.class, () -> ticketService.reassign(999L, req));
            verify(assignmentFeedbackMapper, never()).insert((AssignmentFeedback) any());
        }
    }
}
