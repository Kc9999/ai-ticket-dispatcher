package com.zxf.ticketdispatcher.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@TableName("tickets")
@Getter
@Setter
public class Ticket {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField
    private String title;

    @TableField
    private String description;

    @TableField
    private String status;

    @TableField
    private String priority;

    @TableField
    private String category;

    @TableField
    private String creatorName;

    @TableField("assignee_id")
    private Long assigneeId;
    public Long getAssigneeId() { return assigneeId; }
    public void setAssigneeId(Long assigneeId) { this.assigneeId = assigneeId; }


    @TableField(exist = false)
    private String assigneeName;
    @TableField(exist = false)
    private String assignmentStrategy;


    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
