package com.zxf.ticketdispatcher.service.ai;

import lombok.Getter;
import lombok.Setter;

/**
 * AI 对工单的优先级和分类建议。
 *
 * 内置简单的 JSON 解析（不依赖 Jackson 对象映射，降低耦合）。
 */
@Getter
@Setter
public class AiTicketSuggestion {

    private String priority;
    private String category;
    private String reason;

    public static AiTicketSuggestion fallback() {
        AiTicketSuggestion s = new AiTicketSuggestion();
        s.priority = "MEDIUM";
        s.category = "TASK";
        s.reason = "AI 分析失败，使用默认值";
        return s;
    }

    /**
     * 从简单 JSON 字符串解析。
     *
     * 例如: {"priority":"HIGH","category":"BUG","reason":"核心功能异常"}
     */
    public static AiTicketSuggestion fromJson(String json) {
        AiTicketSuggestion s = new AiTicketSuggestion();
        s.priority  = jsonValue(json, "priority");
        s.category  = jsonValue(json, "category");
        s.reason    = jsonValue(json, "reason");
        return s;
    }

    private static String jsonValue(String json, String key) {
        String search = "\"" + key + "\"";
        int idx = json.indexOf(search);
        if (idx < 0) return null;
        int colon = json.indexOf(":", idx);
        int start = json.indexOf("\"", colon) + 1;
        int end = json.indexOf("\"", start);
        if (start <= 0 || end < 0) return null;
        return json.substring(start, end);
    }
}
