package com.zxf.ticketdispatcher.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zxf.ticketdispatcher.dto.response.AgentStatsResponse;
import com.zxf.ticketdispatcher.entity.User;
import com.zxf.ticketdispatcher.exception.ResourceNotFoundException;
import com.zxf.ticketdispatcher.mapper.TicketMapper;
import com.zxf.ticketdispatcher.mapper.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;



import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AgentServiceTest {

    @Mock
    TicketMapper ticketMapper;

    @Mock
    UserMapper userMapper;

    @InjectMocks
    AgentService agentService;

    private User agent;

    @BeforeEach
    void setUp() {
        agent = new User();
        agent.setId(2L);
        agent.setName("李四");
        agent.setEmail("lisi@example.com");
        agent.setRole("AGENT");
        agent.setCurrentLoad(3);
        agent.setRating(4.8);
    }

    @Nested
    @DisplayName("getMyStats()")
    class GetMyStats {

        @Test
        @DisplayName("正常返回个人统计数据")
        void success() {
            when(userMapper.selectById(2L)).thenReturn(agent);
            when(ticketMapper.selectCount(any(LambdaQueryWrapper.class)))
                    .thenReturn(10L, 2L, 3L, 4L, 1L, 5L);

            AgentStatsResponse resp = agentService.getMyStats(2L);

            assertThat(resp.getUserId()).isEqualTo(2L);
            assertThat(resp.getUserName()).isEqualTo("李四");
            assertThat(resp.getCurrentLoad()).isEqualTo(3);
            assertThat(resp.getRating()).isEqualTo(4.8);
            assertThat(resp.isOverloaded()).isFalse();
            assertThat(resp.getTotalAssigned()).isEqualTo(10L);
            assertThat(resp.getOpenCount()).isEqualTo(2L);
            assertThat(resp.getInProgressCount()).isEqualTo(3L);
            assertThat(resp.getResolvedCount()).isEqualTo(4L);
            assertThat(resp.getClosedCount()).isEqualTo(1L);
            assertThat(resp.getRecentAssigned()).isEqualTo(5L);
        }

        @Test
        @DisplayName("满载状态正确标记")
        void overloadedAgent() {
            agent.setCurrentLoad(5);
            when(userMapper.selectById(2L)).thenReturn(agent);
            when(ticketMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(5L);

            AgentStatsResponse resp = agentService.getMyStats(2L);

            assertThat(resp.isOverloaded()).isTrue();
            assertThat(resp.getCurrentLoad()).isEqualTo(5);
        }

        @Test
        @DisplayName("load 和 rating 为 null 时使用默认值")
        void nullFieldsDefault() {
            agent.setCurrentLoad(null);
            agent.setRating(null);
            when(userMapper.selectById(2L)).thenReturn(agent);
            when(ticketMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(0L);

            AgentStatsResponse resp = agentService.getMyStats(2L);

            assertThat(resp.getCurrentLoad()).isEqualTo(0);
            assertThat(resp.getRating()).isEqualTo(5.0);
            assertThat(resp.isOverloaded()).isFalse();
        }

        @Test
        @DisplayName("用户不存在时抛异常")
        void userNotFound() {
            when(userMapper.selectById(999L)).thenReturn(null);

            assertThrows(ResourceNotFoundException.class, () -> agentService.getMyStats(999L));
        }
    }
}
