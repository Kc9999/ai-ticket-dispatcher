package com.zxf.ticketdispatcher.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
public class UserResponse {

        @Schema(description = "用户 ID")
    private Long id;
        @Schema(description = "姓名")
    private String name;
        @Schema(description = "邮箱")
    private String email;

    @Schema(description = "登录用户名")
    private String username;
        @Schema(description = "角色: AGENT / ADMIN")
    private String role;

    @Schema(description = "当前负载")
    private Integer currentLoad;

    @Schema(description = "好评率")
    private Double rating;
        @Schema(description = "创建时间")
    private LocalDateTime createdAt;
        @Schema(description = "更新时间")
    private LocalDateTime updatedAt;
}
