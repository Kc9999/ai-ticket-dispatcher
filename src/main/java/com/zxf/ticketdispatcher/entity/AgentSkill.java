package com.zxf.ticketdispatcher.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@TableName("agent_skills")
@Getter @Setter
public class AgentSkill {
    @TableId(type = IdType.AUTO)
    private Long id;
    @TableField("user_id") private Long userId;
    @TableField("skill_id") private Long skillId;
    @TableField private Integer proficiency;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
