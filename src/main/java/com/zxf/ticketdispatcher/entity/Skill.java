package com.zxf.ticketdispatcher.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@TableName("skills")
@Getter @Setter
public class Skill {
    @TableId(type = IdType.AUTO)
    private Long id;
    @TableField private String name;
    @TableField private String category;
    @TableField private String description;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
