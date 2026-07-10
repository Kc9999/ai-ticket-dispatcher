package com.zxf.ticketdispatcher.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@TableName("assignment_feedback")
@Getter
@Setter
public class AssignmentFeedback {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("ticket_id")
    private Long ticketId;

    @TableField("original_assignee_id")
    private Long originalAssigneeId;

    @TableField("new_assignee_id")
    private Long newAssigneeId;

    @TableField
    private String reason;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
