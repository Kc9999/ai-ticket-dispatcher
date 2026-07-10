package com.zxf.ticketdispatcher.dto.response;

import lombok.Getter;
import lombok.Setter;

@Getter @Setter
public class LoginResponse {
    private String token;
    private String tokenType = "Bearer";
    private UserResponse user;
}
