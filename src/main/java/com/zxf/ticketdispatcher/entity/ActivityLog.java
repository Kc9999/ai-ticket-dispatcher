package com.zxf.ticketdispatcher.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@TableName("activity_logs")
@Getter @Setter
public class ActivityLog {
    @TableId(type = IdType.AUTO)
    private Long id;
    @TableField("ticket_id") private Long ticketId;
    @TableField("operator_id") private Long operatorId;
    @TableField private String action;
    @TableField private String detail;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(exist = false)
    private String operatorName;
}
