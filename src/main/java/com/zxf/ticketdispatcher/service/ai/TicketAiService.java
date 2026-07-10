package com.zxf.ticketdispatcher.service.ai;

import com.zxf.ticketdispatcher.entity.Ticket;
import com.zxf.ticketdispatcher.entity.User;
import com.zxf.ticketdispatcher.dto.response.UserResponse;
import com.zxf.ticketdispatcher.mapper.EntityMapper;
import dev.langchain4j.model.chat.ChatModel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.stream.Collectors;

/**
 * AI 驱动的工单分析服务。
 *
 * 封装 LangChain4j ChatModel 调用，提供工单优先级分类建议
 * 和处理人推荐能力。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TicketAiService {

    private final ChatModel chatModel;

    /** AI 调用重试配置 */
    private static final int MAX_RETRIES = 2;
    private static final long RETRY_BASE_DELAY_MS = 500;

    private String callWithRetry(String prompt) {
        Exception last = null;
        for (int i = 0; i <= MAX_RETRIES; i++) {
            try {
                return chatModel.chat(prompt);
            } catch (Exception e) {
                last = e;
                if (i < MAX_RETRIES) {
                    log.warn("AI 调用失败（第{}次重试）: {}", i + 1, e.getMessage());
                    try { Thread.sleep(RETRY_BASE_DELAY_MS * (i + 1)); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); break; }
                }
            }
        }
        log.error("AI 调用重试全部失败({}次): {}", MAX_RETRIES + 1, last != null ? last.getMessage() : "未知");
        // 让调用方处理异常，统一走 fallback
        throw new RuntimeException("AI 调用失败（重试" + MAX_RETRIES + "次后）", last);
    }

    /**
     * 根据工单标题和描述，建议优先级和分类。
     */
    public AiTicketSuggestion suggest(Ticket ticket) {
        log.info("AI 分析工单: id={}, title={}", ticket.getId(), ticket.getTitle());

        String prompt = buildSuggestionPrompt(ticket.getTitle(), ticket.getDescription());

        log.debug("AI prompt:\n{}", prompt);
        String response = callWithRetry(prompt);
        log.info("AI 响应:\n{}", response);

        return parseSuggestion(response);
    }

    /**
     * 推荐最佳处理人。
     */
    public UserResponse suggestAssignee(Ticket ticket, List<User> agents) {
        if (agents == null || agents.isEmpty()) {
            return null;
        }

        log.info("AI 推荐处理人: ticketId={}, candidates={}",
                ticket.getId(), agents.size());

        String prompt = buildAssigneePrompt(
                ticket.getTitle(), ticket.getDescription(),
                agents);

        log.debug("AI prompt (assignee):\n{}", prompt);
        String response = callWithRetry(prompt);
        log.info("AI 响应 (assignee):\n{}", response);

        Long assigneeId = parseAssigneeId(response);
        if (assigneeId == null) {
            return null;
        }

        return agents.stream()
                .filter(u -> u.getId().equals(assigneeId))
                .findFirst()
                .map(EntityMapper::toResponse)
                .orElse(null);
    }

    // ─────── prompt 模板 ───────

    private String buildSuggestionPrompt(String title, String description) {
        return """
                你是一个 IT 服务台的技术专家，请根据以下工单信息进行分析。

                【工单标题】
                %s

                【工单描述】
                %s

                请完成以下两个判断，并用严格 JSON 格式返回（不要包含任何其他文字）：

                {
                  "priority": "LOW|MEDIUM|HIGH|CRITICAL",
                  "category": "BUG|FEATURE|TASK|SUPPORT",
                  "reason": "简短的判断理由，一句话"
                }

                优先级判断依据：
                - CRITICAL: 核心业务中断，影响大量用户，需立即响应
                - HIGH: 重要功能故障，影响正常使用
                - MEDIUM: 一般问题或需求，可按排期处理
                - LOW: 优化建议、体验改进

                分类判断依据：
                - BUG: 功能异常、报错、显示错误
                - FEATURE: 新需求、功能改进
                - TASK: 日常运维、配置变更
                - SUPPORT: 使用咨询、账号问题
                """.formatted(title, description);
    }

    private String buildAssigneePrompt(String title, String description, List<User> agents) {
        String agentList = agents.stream()
                .map(u -> "  - id=%d, 姓名=%s, 角色=%s".formatted(
                        u.getId(), u.getName(), u.getRole()))
                .collect(Collectors.joining("\n"));

        return """
                你是一个 IT 服务台的调度员，请根据以下信息推荐最合适的处理人。

                【工单标题】
                %s

                【工单描述】
                %s

                【候选处理人】
                %s

                请选出最合适的处理人，并返回一个严格 JSON（不要包含任何其他文字）：

                {
                  "assigneeId": <推荐处理人的 id>,
                  "reason": "简短的推荐理由，一句话"
                }

                推荐时综合考虑：工单的紧急程度、处理人的角色（AGENT=普通处理人, ADMIN=管理员），以及工单领域与处理人能力的匹配。
                """.formatted(title, description, agentList);
    }

    // ─────── 响应解析 ───────

    private AiTicketSuggestion parseSuggestion(String response) {
        try {
            String json = extractJson(response);
            AiTicketSuggestion s = AiTicketSuggestion.fromJson(json);
            // JSON 提取到了但字段解析为空时 fallback
            if (s.getPriority() == null || s.getCategory() == null) {
                log.warn("AI 响应的 JSON 不完整, 使用默认值");
                return AiTicketSuggestion.fallback();
            }
            return s;
        } catch (Exception e) {
            log.warn("AI 响应解析失败: {}", e.getMessage());
            return AiTicketSuggestion.fallback();
        }
    }

    private Long parseAssigneeId(String response) {
        try {
            String json = extractJson(response);
            int idx = json.indexOf("\"assigneeId\"");
            if (idx < 0) return null;
            int colon = json.indexOf(":", idx);
            int end = json.indexOf(",", colon);
            if (end < 0) end = json.indexOf("}", colon);
            String num = json.substring(colon + 1, end).trim();
            return Long.parseLong(num);
        } catch (Exception e) {
            log.warn("AI assignee 响应解析失败: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 从 AI 响应中提取 JSON 片段。
     */
    private String extractJson(String response) {
        int start = response.indexOf("{");
        int end = response.lastIndexOf("}");
        if (start >= 0 && end > start) {
            return response.substring(start, end + 1);
        }
        return response;
    }
}
