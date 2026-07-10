package com.zxf.ticketdispatcher.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zxf.ticketdispatcher.entity.AgentSkill;
import com.zxf.ticketdispatcher.entity.Skill;
import com.zxf.ticketdispatcher.entity.User;
import com.zxf.ticketdispatcher.exception.ResourceNotFoundException;
import com.zxf.ticketdispatcher.mapper.AgentSkillMapper;
import com.zxf.ticketdispatcher.mapper.SkillMapper;
import com.zxf.ticketdispatcher.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class SkillService {

    private final SkillMapper skillMapper;
    private final AgentSkillMapper agentSkillMapper;
    private final UserMapper userMapper;

    public List<Skill> listAll() {
        return skillMapper.selectList(null);
    }

    @Transactional
    public Skill create(Skill skill) {
        skillMapper.insert(skill);
        log.info("技能创建: id={}, name={}", skill.getId(), skill.getName());
        return skill;
    }

    @Transactional
    public void delete(Long id) {
        Skill skill = skillMapper.selectById(id);
        if (skill == null) throw new ResourceNotFoundException("Skill", id);
        agentSkillMapper.delete(new LambdaQueryWrapper<AgentSkill>().eq(AgentSkill::getSkillId, id));
        skillMapper.deleteById(id);
        log.info("技能删除: id={}, name={}", id, skill.getName());
    }

    /** 获取客服的技能 ID 集合 */
    public List<Long> getAgentSkillIds(Long userId) {
        return agentSkillMapper.selectList(
                new LambdaQueryWrapper<AgentSkill>().eq(AgentSkill::getUserId, userId))
                .stream().map(AgentSkill::getSkillId).toList();
    }

    /** 设置客服技能 */
    @Transactional
    public void setAgentSkills(Long userId, List<Long> skillIds) {
        if (userMapper.selectById(userId) == null)
            throw new ResourceNotFoundException("User", userId);
        agentSkillMapper.delete(
                new LambdaQueryWrapper<AgentSkill>().eq(AgentSkill::getUserId, userId));
        for (Long skillId : skillIds) {
            AgentSkill as = new AgentSkill();
            as.setUserId(userId);
            as.setSkillId(skillId);
            as.setProficiency(3);
            agentSkillMapper.insert(as);
        }
        log.info("客服技能更新: userId={}, skills={}", userId, skillIds);
    }

    /** 按技能匹配度对客服排序（匹配数降序） */
    public List<User> rankBySkills(List<User> agents, List<Long> requiredSkillIds) {
        if (requiredSkillIds == null || requiredSkillIds.isEmpty()) return agents;

        Map<Long, List<Long>> agentSkills = agentSkillMapper.selectList(null).stream()
                .collect(Collectors.groupingBy(AgentSkill::getUserId,
                        Collectors.mapping(AgentSkill::getSkillId, Collectors.toList())));

        return agents.stream()
                .sorted((a, b) -> {
                    long matchA = agentSkills.getOrDefault(a.getId(), List.of()).stream()
                            .filter(requiredSkillIds::contains).count();
                    long matchB = agentSkills.getOrDefault(b.getId(), List.of()).stream()
                            .filter(requiredSkillIds::contains).count();
                    return Long.compare(matchB, matchA);
                })
                .toList();
    }

/** 根据技能名称查找对应的 ID 列表（用于分类→技能映射）。 */
    public List<Long> resolveSkillIds(List<String> names) {
        if (names == null || names.isEmpty()) return List.of();
        List<Skill> skills = skillMapper.selectList(
                new LambdaQueryWrapper<Skill>().in(Skill::getName, names));
        return skills.stream().map(Skill::getId).toList();
    }
}
