package com.zxf.ticketdispatcher;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.zxf.ticketdispatcher.mapper")
public class AiTicketDispatcherApplication {

    public static void main(String[] args) {
        SpringApplication.run(AiTicketDispatcherApplication.class, args);
    }
}
