package com.zxf.ticketdispatcher.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@TableName("assignment_logs")
@Getter
@Setter
public class AssignmentLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("ticket_id")
    private Long ticketId;

    @TableField("assignee_id")
    private Long assigneeId;

    /** 分配策略: AI_MATCH / LOAD_BALANCE / FALLBACK */
    @TableField
    private String strategy;

    /** 分配理由 */
    @TableField
    private String reason;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
