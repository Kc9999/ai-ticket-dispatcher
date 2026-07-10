package com.zxf.ticketdispatcher.service.assignment;

import com.zxf.ticketdispatcher.entity.User;
import com.zxf.ticketdispatcher.service.SkillService;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AssignmentEngineTest {

    @Mock com.zxf.ticketdispatcher.mapper.UserMapper userMapper;
    @Mock SkillService skillService;
    @InjectMocks AssignmentEngine engine;

    private User u1, u2, u3, u4;

    @BeforeEach
    void setUp() {
        u1 = buildAgent(1L, "张三", 1, 5.0);
        u2 = buildAgent(2L, "李四", 1, 3.5);
        u3 = buildAgent(3L, "王五", 4, 4.8);
        u4 = buildAgent(4L, "赵六", 5, 4.0);
        lenient().when(skillService.rankBySkills(any(), any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(skillService.getAgentSkillIds(any())).thenReturn(List.of());
        lenient().when(skillService.resolveSkillIds(any())).thenReturn(List.of());
    }

    private User buildAgent(Long id, String name, int load, double rating) {
        User u = new User();
        u.setId(id); u.setName(name); u.setEmail(name + "@test.com");
        u.setRole("AGENT"); u.setCurrentLoad(load);
        u.setRating(rating); u.setCreatedAt(LocalDateTime.now()); u.setUpdatedAt(LocalDateTime.now());
        return u;
    }

    @Nested @DisplayName("AI_MATCH")
    class AiMatch {
        @Test @DisplayName("AI推荐未满载→命中")
        void hit() { var r = engine.assign(List.of(u1, u3), 1L, null); assertThat(r.getStrategy()).isEqualTo("AI_MATCH"); assertThat(r.getAssignee().getId()).isEqualTo(1L); }
        @Test @DisplayName("AI推荐已满载→LOAD_BALANCE")
        void overloaded() { var r = engine.assign(List.of(u4, u1), 4L, null); assertThat(r.getStrategy()).isEqualTo("LOAD_BALANCE"); assertThat(r.getAssignee().getId()).isEqualTo(1L); }
    }

    @Nested @DisplayName("LOAD_BALANCE")
    class LoadBalance {
        @Test @DisplayName("同负载→好评率高")
        void rating() { var r = engine.assign(List.of(u1, u2), null, null); assertThat(r.getAssignee().getId()).isEqualTo(1L); }
        @Test @DisplayName("同好评率→负载低")
        void load() { var a = buildAgent(10L,"A",2,4.5); var b = buildAgent(11L,"B",1,4.5); var r = engine.assign(List.of(a,b), null, null); assertThat(r.getAssignee().getId()).isEqualTo(11L); }
        @Test @DisplayName("多维度")
        void multi() { var r = engine.assign(List.of(u1,u2,u3), null, null); assertThat(r.getAssignee().getId()).isEqualTo(1L); }
    }

    @Nested @DisplayName("FALLBACK")
    class Fallback {
        @Test @DisplayName("全体满载→兜底")
        void all() { var r = engine.assign(List.of(u4, buildAgent(5L,"过载",8,5.0)), null, null); assertThat(r.getStrategy()).isEqualTo("FALLBACK"); assertThat(r.getAssignee().getId()).isEqualTo(4L); }
    }

    @Nested @DisplayName("边界条件")
    class Edge {
        @Test @DisplayName("空列表") void empty() { assertThat(engine.assign(List.of(), null, null).isSuccess()).isFalse(); }
        @Test @DisplayName("null") void nullList() { assertThat(engine.assign(null, null, null).isSuccess()).isFalse(); }
    }
}
