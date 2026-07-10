package com.zxf.ticketdispatcher.service.assignment;

import com.zxf.ticketdispatcher.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class AssignmentEngineTest {

    @Mock
    com.zxf.ticketdispatcher.mapper.UserMapper userMapper;

    @InjectMocks
    AssignmentEngine engine;

    private User lowLoadHighRating;
    private User lowLoadLowRating;
    private User highLoad;
    private User maxLoad;

    @BeforeEach
    void setUp() {
        lowLoadHighRating = buildAgent(1L, "张三", 1, 5.0);
        lowLoadLowRating  = buildAgent(2L, "李四", 1, 3.5);
        highLoad          = buildAgent(3L, "王五", 4, 4.8);
        maxLoad           = buildAgent(4L, "赵六", 5, 4.0);
    }

    private User buildAgent(Long id, String name, int load, double rating) {
        User u = new User();
        u.setId(id);
        u.setName(name);
        u.setEmail(name + "@test.com");
        u.setRole("AGENT");
        u.setCurrentLoad(load);
        u.setRating(rating);
        u.setCreatedAt(LocalDateTime.now());
        u.setUpdatedAt(LocalDateTime.now());
        return u;
    }

    // ──────────────────────────────
    //  AI_MATCH 策略
    // ──────────────────────────────

    @Nested
    @DisplayName("AI_MATCH 策略")
    class AiMatch {

        @Test
        @DisplayName("AI 推荐的处理人未满载 → 直接命中")
        void aiPickHit() {
            var agents = List.of(lowLoadHighRating, highLoad);
            AssignmentResult result = engine.assign(agents, 1L);  // AI 推荐 张三

            assertThat(result.isSuccess()).isTrue();
            assertThat(result.getStrategy()).isEqualTo("AI_MATCH");
            assertThat(result.getAssignee().getId()).isEqualTo(1L);
        }

        @Test
        @DisplayName("AI 推荐的处理人已满载 → 跳过，走负载均衡")
        void aiPickOverloaded() {
            var agents = List.of(maxLoad, lowLoadHighRating);
            // AI 推荐赵六(id=4)但已满载, 应回到负载均衡选张三(id=1)
            AssignmentResult result = engine.assign(agents, 4L);

            assertThat(result.isSuccess()).isTrue();
            assertThat(result.getStrategy()).isEqualTo("LOAD_BALANCE");
            assertThat(result.getAssignee().getId()).isEqualTo(1L);
        }
    }

    // ──────────────────────────────
    //  LOAD_BALANCE 策略
    // ──────────────────────────────

    @Nested
    @DisplayName("LOAD_BALANCE 策略")
    class LoadBalance {

        @Test
        @DisplayName("负载相同 → 选好评率最高的")
        void sameLoadPickBestRating() {
            var agents = List.of(lowLoadHighRating, lowLoadLowRating);

            AssignmentResult result = engine.assign(agents, null);

            assertThat(result.getStrategy()).isEqualTo("LOAD_BALANCE");
            assertThat(result.getAssignee().getId()).isEqualTo(1L);  // rating 5.0
        }

        @Test
        @DisplayName("好评率相同 → 选负载最低的")
        void sameRatingPickLowestLoad() {
            var agentA = buildAgent(10L, "A", 2, 4.5);
            var agentB = buildAgent(11L, "B", 1, 4.5);
            var agents = List.of(agentA, agentB);

            AssignmentResult result = engine.assign(agents, null);

            assertThat(result.getAssignee().getId()).isEqualTo(11L);  // load=1
        }

        @Test
        @DisplayName("正常多维度排序：负载优先，好评率次之")
        void multiDimension() {
            var agents = List.of(lowLoadHighRating, lowLoadLowRating, highLoad);

            AssignmentResult result = engine.assign(agents, null);

            // 应选负载最低中好评率最高的 → 张三(load=1, rating=5.0)
            assertThat(result.getAssignee().getId()).isEqualTo(1L);
        }
    }

    // ──────────────────────────────
    //  FALLBACK 策略（全体满载）
    // ──────────────────────────────

    @Nested
    @DisplayName("FALLBACK 降级策略")
    class Fallback {

        @Test
        @DisplayName("全体满载 → 选负载最低的兜底")
        void allOverloaded() {
            var agents = List.of(maxLoad, buildAgent(5L, "过载", 8, 5.0));

            AssignmentResult result = engine.assign(agents, null);

            assertThat(result.isSuccess()).isTrue();
            assertThat(result.getStrategy()).isEqualTo("FALLBACK");
            assertThat(result.getAssignee().getId()).isEqualTo(4L);  // load=5 < 8
        }
    }

    // ──────────────────────────────
    //  边界条件
    // ──────────────────────────────

    @Nested
    @DisplayName("边界条件")
    class EdgeCases {

        @Test
        @DisplayName("空列表 → 分配失败")
        void emptyList() {
            AssignmentResult result = engine.assign(List.of(), null);
            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getStrategy()).isEqualTo("FAILED");
        }

        @Test
        @DisplayName("null 列表 → 分配失败")
        void nullList() {
            AssignmentResult result = engine.assign(null, null);
            assertThat(result.isSuccess()).isFalse();
        }
    }
}
