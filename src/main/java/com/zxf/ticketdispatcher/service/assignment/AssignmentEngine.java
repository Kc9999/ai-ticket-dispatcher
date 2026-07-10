package com.zxf.ticketdispatcher.service.assignment;

import com.zxf.ticketdispatcher.entity.User;
import com.zxf.ticketdispatcher.mapper.UserMapper;
import com.zxf.ticketdispatcher.service.SkillService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * 工单分配引擎。
 *
 * 核心算法：
 * - 技能匹配：根据工单类别筛选合适的处理人
 * - 排序：按负载升序 + 好评率降序 + AI 推荐加权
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

    /** 负载满载阈值（含）。超过此值的处理人不再自动分配，除非全体满载。 */
    private static final int LOAD_THRESHOLD = 5;

    /**
     * 执行分配。
     *
     * @param agents       候选处理人列表（通常为全体 agent）
     * @param aiAssigneeId AI 推荐的处理人 ID（可为 null）
     * @return 分配结果
     */
    public AssignmentResult assign(List<User> agents, Long aiAssigneeId) {
        if (agents == null || agents.isEmpty()) {
            return AssignmentResult.fallback("没有可用的处理人");
        }

        // ── Step 1: 未满载的处理人 ──
        List<User> available = agents.stream()
                .filter(u -> u.getCurrentLoad() != null && u.getCurrentLoad() < LOAD_THRESHOLD)
                .toList();

        // ── Step 2: AI 推荐加权 ──
        if (aiAssigneeId != null && !available.isEmpty()) {
            Optional<User> aiPick = available.stream()
                    .filter(u -> u.getId().equals(aiAssigneeId))
                    .findFirst();
            if (aiPick.isPresent()) {
                User pick = aiPick.get();
                log.info("分配引擎: AI 推荐命中 -> id={}, name={}, load={}, rating={}",
                        pick.getId(), pick.getName(), pick.getCurrentLoad(), pick.getRating());
                return AssignmentResult.success(pick, "AI_MATCH",
                        "AI 推荐处理人，负载=%d, 好评率=%.1f"
                                .formatted(pick.getCurrentLoad(), pick.getRating()));
            }
        }

        // ── Step 2.5: 技能匹配排序（排除 AI 未命中时仍按技能偏好排序）——
        // 使用技能需求为 BUG→Java/前端, SUPPORT→用户系统, FEATURE→全栈
        List<Long> preferredSkills = aiAssigneeId == null ? null : skillService.getAgentSkillIds(aiAssigneeId);
        List<User> sorted = (preferredSkills != null && !preferredSkills.isEmpty())
                ? skillService.rankBySkills(available, preferredSkills)
                : skillService.rankBySkills(available, List.of());

        // ── Step 3: 负载均衡排序（在技能排序结果上取最优）──
        if (!sorted.isEmpty()) {
            User best = sorted.stream()
                    .min(Comparator
                            .comparingInt((User u) -> u.getCurrentLoad() == null ? 999 : u.getCurrentLoad())
                            .thenComparing(Comparator
                                    .comparingDouble((User u) -> u.getRating() == null ? 0.0 : u.getRating())
                                    .reversed()))
                    .orElseThrow();

            log.info("分配引擎: 负载均衡 -> id={}, name={}, load={}, rating={}",
                    best.getId(), best.getName(), best.getCurrentLoad(), best.getRating());
            return AssignmentResult.success(best, "LOAD_BALANCE",
                    "负载均衡: 当前负载=%d, 好评率=%.1f"
                            .formatted(best.getCurrentLoad(), best.getRating()));
        }

        // ── Step 4: 满载降级兜底 ──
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

    /**
     * 从数据库获取所有处理人（排除异常角色数据）。
     */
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
