package com.zxf.ticketdispatcher.controller;

import com.zxf.ticketdispatcher.entity.Skill;
import com.zxf.ticketdispatcher.service.SkillService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Tag(name = "技能标签管理", description = "技能字典 CRUD + 客服技能分配")
@RestController
@RequestMapping("/api/v1/skills")
@RequiredArgsConstructor
public class SkillController {

    private final SkillService skillService;

    @Operation(summary = "所有技能列表")
    @GetMapping
    public ResponseEntity<List<Skill>> listAll() {
        return ResponseEntity.ok(skillService.listAll());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "创建技能")
    @PostMapping
    public ResponseEntity<Skill> create(@Valid @RequestBody Skill skill) {
        return ResponseEntity.status(HttpStatus.CREATED).body(skillService.create(skill));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "删除技能")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        skillService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "设置客服技能")
    @PutMapping("/agents/{userId}")
    public ResponseEntity<Void> setAgentSkills(@PathVariable Long userId, @RequestBody Map<String, List<Long>> body) {
        skillService.setAgentSkills(userId, body.getOrDefault("skillIds", List.of()));
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "查看客服技能")
    @GetMapping("/agents/{userId}")
    public ResponseEntity<List<Long>> getAgentSkills(@PathVariable Long userId) {
        return ResponseEntity.ok(skillService.getAgentSkillIds(userId));
    }
}
