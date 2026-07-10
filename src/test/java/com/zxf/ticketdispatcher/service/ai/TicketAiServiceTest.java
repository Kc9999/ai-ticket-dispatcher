package com.zxf.ticketdispatcher.service.ai;

import com.zxf.ticketdispatcher.entity.Ticket;
import com.zxf.ticketdispatcher.entity.User;
import com.zxf.ticketdispatcher.dto.response.UserResponse;
import dev.langchain4j.model.chat.ChatModel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TicketAiServiceTest {

    @Mock
    private ChatModel chatModel;

    @InjectMocks
    private TicketAiService aiService;

    private Ticket sampleTicket;
    private List<User> agents;

    @BeforeEach
    void setUp() {
        sampleTicket = new Ticket();
        sampleTicket.setId(100L);
        sampleTicket.setTitle("登录页面样式异常");
        sampleTicket.setDescription("移动端登录按钮被遮住了，用户看不到登录入口");
        sampleTicket.setCreatorName("张三");
        sampleTicket.setCreatedAt(LocalDateTime.now());
        sampleTicket.setUpdatedAt(LocalDateTime.now());

        User agent1 = new User();
        agent1.setId(2L);
        agent1.setName("李四");
        agent1.setRole("AGENT");
        agent1.setCreatedAt(LocalDateTime.now());
        agent1.setUpdatedAt(LocalDateTime.now());

        User agent2 = new User();
        agent2.setId(3L);
        agent2.setName("王五");
        agent2.setRole("ADMIN");
        agent2.setCreatedAt(LocalDateTime.now());
        agent2.setUpdatedAt(LocalDateTime.now());

        agents = List.of(agent1, agent2);
    }

    @Test
    @DisplayName("正常解析 AI 返回的优先级和分类建议")
    void suggestPriorityAndCategory() {
        when(chatModel.chat(anyString())).thenReturn(
                "{\"priority\":\"HIGH\",\"category\":\"BUG\",\"reason\":\"核心业务流程阻塞\"}");

        AiTicketSuggestion suggestion = aiService.suggest(sampleTicket);

        assertThat(suggestion.getPriority()).isEqualTo("HIGH");
        assertThat(suggestion.getCategory()).isEqualTo("BUG");
        assertThat(suggestion.getReason()).isEqualTo("核心业务流程阻塞");
    }

    @Test
    @DisplayName("AI 返回外层包裹说明文字时仍能提取 JSON")
    void suggestWithWrappedText() {
        when(chatModel.chat(anyString())).thenReturn(
                "分析如下：\n{\"priority\":\"MEDIUM\",\"category\":\"FEATURE\",\"reason\":\"体验优化需求\"}\n请确认。");

        AiTicketSuggestion suggestion = aiService.suggest(sampleTicket);

        assertThat(suggestion.getPriority()).isEqualTo("MEDIUM");
        assertThat(suggestion.getCategory()).isEqualTo("FEATURE");
    }

    @Test
    @DisplayName("AI 返回非标准格式时 fallback 到默认值")
    void suggestWithFallback() {
        when(chatModel.chat(anyString())).thenReturn("无法判断这个工单的类型...");

        AiTicketSuggestion suggestion = aiService.suggest(sampleTicket);

        assertThat(suggestion.getPriority()).isEqualTo("MEDIUM");
        assertThat(suggestion.getCategory()).isEqualTo("TASK");
        assertThat(suggestion.getReason()).isEqualTo("AI 分析失败，使用默认值");
    }

    @Test
    @DisplayName("推荐处理人成功")
    void suggestAssigneeSuccess() {
        when(chatModel.chat(anyString())).thenReturn(
                "{\"assigneeId\": 2, \"reason\": \"前端显示问题，适合前端工程师处理\"}");

        UserResponse result = aiService.suggestAssignee(sampleTicket, agents);

        assertThat(result).isNotNull();
        assertThat(result.getId()).isEqualTo(2L);
        assertThat(result.getName()).isEqualTo("李四");
    }

    @Test
    @DisplayName("空处理人列表返回 null")
    void suggestAssigneeWithEmptyList() {
        UserResponse result = aiService.suggestAssignee(sampleTicket, List.of());
        assertThat(result).isNull();
    }

    @Test
    @DisplayName("AI 返回无效 assigneeId 时返回 null")
    void suggestAssigneeWithInvalidId() {
        when(chatModel.chat(anyString())).thenReturn(
                "{\"assigneeId\": 999, \"reason\": \"推荐理由\"}");

        UserResponse result = aiService.suggestAssignee(sampleTicket, agents);
        assertThat(result).isNull();
    }
}
