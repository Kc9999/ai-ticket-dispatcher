package com.zxf.ticketdispatcher.service.assignment;

import com.zxf.ticketdispatcher.entity.User;
import com.zxf.ticketdispatcher.mapper.UserMapper;
import com.zxf.ticketdispatcher.service.SkillService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * 工单分配引擎。
 *
 * 核心算法：
 * - 技能匹配：根据工单 category 映射到所需技能，按匹配度排序处理人
 * - 排序：技能匹配 → 负载升序 + 好评率降序 + AI 推荐加权
 * - 满载降级：当所有匹配的处理人负载都 >= threshold 时，选负载最低的兜底
 *
 * 事务边界由调用方（TicketService）统一管理。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AssignmentEngine {

    private final UserMapper userMapper;
    private final SkillService skillService;

    private static final int LOAD_THRESHOLD = 5;

    /** 工单分类 → 所需技能名称的映射。 */
    private static final Map<String, List<String>> CATEGORY_SKILL_MAP = Map.of(
        "BUG",     List.of("Java", "前端", "数据库"),
        "FEATURE", List.of("Java", "Python", "前端"),
        "TASK",    List.of("运维", "数据库"),
        "SUPPORT", List.of("用户系统", "英文", "支付"),
        "PAYMENT", List.of("支付", "Java")
    );

    /**
     * 执行分配。
     *
     * @param agents       候选处理人列表（通常为全体 agent）
     * @param aiAssigneeId AI 推荐的处理人 ID（可为 null）
     * @param category     工单分类（用于技能匹配，可为 null）
     */
    public AssignmentResult assign(List<User> agents, Long aiAssigneeId, String category) {
        if (agents == null || agents.isEmpty()) {
            return AssignmentResult.fallback("没有可用的处理人");
        }

        // ── Step 0: 根据分类解析所需技能 ──
        List<Long> requiredSkillIds = resolveCategorySkills(category);
        if (!requiredSkillIds.isEmpty()) {
            agents = skillService.rankBySkills(agents, requiredSkillIds);
            log.debug("分配引擎: 技能匹配排序完成, category={}, requiredSkills={}", category, requiredSkillIds);
        }

        // ── Step 1: 未满载的处理人（但保留技能排序后的顺序）──
        List<User> available = agents.stream()
                .filter(u -> u.getCurrentLoad() != null && u.getCurrentLoad() < LOAD_THRESHOLD)
                .toList();

        // ── Step 2: AI 推荐加权（在技能排序后的未满载人群中检查）──
        if (aiAssigneeId != null && !available.isEmpty()) {
            Optional<User> aiPick = available.stream()
                    .filter(u -> u.getId().equals(aiAssigneeId))
                    .findFirst();
            if (aiPick.isPresent()) {
                User pick = aiPick.get();
                log.info("分配引擎: AI 推荐命中 -> id={}, name={}, load={}, rating={}",
                        pick.getId(), pick.getName(), pick.getCurrentLoad(), pick.getRating());
                return AssignmentResult.success(pick, "AI_MATCH",
                        "AI 推荐 + 技能匹配, 负载=%d, 好评率=%.1f"
                                .formatted(pick.getCurrentLoad(), pick.getRating()));
            }
        }

        // ── Step 3: 负载均衡排序（技能已排序，同匹配度下负载低优先）──
        if (!available.isEmpty()) {
            User best = available.stream()
                    .min(Comparator
                            .comparingInt((User u) -> u.getCurrentLoad() == null ? 999 : u.getCurrentLoad())
                            .thenComparing(Comparator
                                    .comparingDouble((User u) -> u.getRating() == null ? 0.0 : u.getRating())
                                    .reversed()))
                    .orElseThrow();

            String strategy = requiredSkillIds.isEmpty() ? "LOAD_BALANCE" : "SKILL_MATCH";
            log.info("分配引擎: {} -> id={}, name={}, load={}, rating={}",
                    strategy, best.getId(), best.getName(), best.getCurrentLoad(), best.getRating());
            return AssignmentResult.success(best, strategy,
                    "%s: 负载=%d, 好评率=%.1f".formatted(
                            strategy.equals("SKILL_MATCH") ? "技能匹配 + 负载均衡" : "负载均衡",
                            best.getCurrentLoad(), best.getRating()));
        }

        // ── Step 4: 满载降级兜底（仍保留技能排序顺序）──
        User fallbackUser = agents.stream()
                .min(Comparator.comparingInt(u -> u.getCurrentLoad() == null ? 999 : u.getCurrentLoad()))
                .orElse(null);
        if (fallbackUser != null) {
            log.warn("分配引擎: 全体满载, 降级兜底 -> id={}, name={}, load={}",
                    fallbackUser.getId(), fallbackUser.getName(), fallbackUser.getCurrentLoad());
            return AssignmentResult.success(fallbackUser, "FALLBACK",
                    "全体满载，降级选负载最低: id=%d, load=%d"
                            .formatted(fallbackUser.getId(), fallbackUser.getCurrentLoad()));
        }

        return AssignmentResult.fallback("分配失败：无可用处理人");
    }

    /** 根据工单分类查找对应的技能 ID 列表。 */
    private List<Long> resolveCategorySkills(String category) {
        if (category == null) return List.of();
        List<String> names = CATEGORY_SKILL_MAP.get(category.toUpperCase());
        if (names == null || names.isEmpty()) return List.of();
        return skillService.resolveSkillIds(names);
    }

    public List<User> fetchAgents() {
        List<User> agents = userMapper.selectList(null);
        if (agents != null) {
            agents = agents.stream()
                    .filter(u -> u.getRole() != null)
                    .toList();
        }
        log.debug("分配引擎: 查询处理人列表, count={}", agents != null ? agents.size() : 0);
        return agents;
    }
}
