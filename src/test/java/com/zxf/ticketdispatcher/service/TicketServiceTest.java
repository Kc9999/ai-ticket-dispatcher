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
import com.zxf.ticketdispatcher.mapper.TicketMapper;
import com.zxf.ticketdispatcher.mapper.UserMapper;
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
    //  create()
    // ──────────────────────────────

    @Nested
    @DisplayName("create()")
    class Create {

        @Test
        @DisplayName("无处理人时创建成功")
        void noAssignee() {
            when(ticketMapper.insert(any(Ticket.class))).thenReturn(1);

            TicketResponse resp = ticketService.create(createReq);

            assertThat(resp.getTitle()).isEqualTo("新增导出功能");
            assertThat(resp.getStatus()).isEqualTo("OPEN");
            assertThat(resp.getPriority()).isEqualTo("MEDIUM");
            assertThat(resp.getCategory()).isEqualTo("FEATURE");
            assertThat(resp.getAssigneeId()).isNull();
            verify(ticketMapper).insert(any(Ticket.class));
            verifyNoInteractions(userMapper);
        }

        @Test
        @DisplayName("有处理人时创建成功")
        void withAssignee() {
            createReq.setAssigneeId(2L);
            when(userMapper.selectById(2L)).thenReturn(agent);
            when(ticketMapper.insert(any(Ticket.class))).thenReturn(1);

            TicketResponse resp = ticketService.create(createReq);

            assertThat(resp.getTitle()).isEqualTo("新增导出功能");
            assertThat(resp.getAssigneeId()).isEqualTo(2L);
            assertThat(resp.getAssigneeName()).isEqualTo("李四");
            verify(userMapper, times(2)).selectById(2L);
        }

        @Test
        @DisplayName("处理人不存在时抛异常")
        void assigneeNotFound() {
            createReq.setAssigneeId(999L);
            when(userMapper.selectById(999L)).thenReturn(null);

            assertThrows(ResourceNotFoundException.class, () -> ticketService.create(createReq));
            verify(ticketMapper, never()).insert(any(Ticket.class));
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
