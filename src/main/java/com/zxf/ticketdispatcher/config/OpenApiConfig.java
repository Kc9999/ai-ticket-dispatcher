package com.zxf.ticketdispatcher.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI customOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("AI Ticket Dispatcher API")
                        .version("v0.3-SNAPSHOT")
                        .description("智能工单分配系统 — Phase 1 REST API，含工单 CRUD、分页筛选、用户管理"))
                .servers(List.of(
                        new Server().url("http://localhost:8180").description("本地开发环境")
                ));
    }
}
