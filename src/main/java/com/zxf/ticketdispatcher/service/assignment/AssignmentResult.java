package com.zxf.ticketdispatcher.service.assignment;

import com.zxf.ticketdispatcher.entity.User;
import lombok.Getter;
import lombok.Setter;

/**
 * 分配引擎返回的结果。
 *
 * 内含：选中的处理人、分配策略标识、分配理由。
 */
@Getter
@Setter
public class AssignmentResult {

    private User   assignee;
    private String strategy;   // AI_MATCH / LOAD_BALANCE / FALLBACK
    private String reason;

    /** 分配成功 */
    public static AssignmentResult success(User assignee, String strategy, String reason) {
        AssignmentResult r = new AssignmentResult();
        r.assignee = assignee;
        r.strategy = strategy;
        r.reason   = reason;
        return r;
    }

    /** 分配失败（无可用处理人） */
    public static AssignmentResult fallback(String reason) {
        AssignmentResult r = new AssignmentResult();
        r.assignee = null;
        r.strategy = "FAILED";
        r.reason   = reason;
        return r;
    }

    public boolean isSuccess() {
        return assignee != null && !"FAILED".equals(strategy);
    }
}
