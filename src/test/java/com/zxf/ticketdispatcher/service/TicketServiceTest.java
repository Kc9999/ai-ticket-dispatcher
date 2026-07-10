package com.zxf.ticketdispatcher.service;

import com.baomidou.mybatisplus.core.metadata.OrderItem;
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
    TicketAiService aiService;

    @Mock
    AssignmentEngine assignmentEngine;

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
                when(assignmentEngine.assign(anyList(), eq(null))).thenReturn(result);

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
                when(assignmentEngine.assign(anyList(), eq(2L))).thenReturn(result);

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
                when(assignmentEngine.assign(anyList(), any())).thenReturn(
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
                    null, null, null, null, null, 0, 20, "createdAt,desc");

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
                    null, null, null, null, "白屏", 0, 20, null);

            assertThat(result.getContent()).isEmpty();
            assertThat(result.getTotalElements()).isZero();
            verify(ticketMapper).selectCount(any());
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
}
