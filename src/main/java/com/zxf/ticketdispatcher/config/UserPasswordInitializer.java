package com.zxf.ticketdispatcher.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zxf.ticketdispatcher.entity.User;
import com.zxf.ticketdispatcher.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class UserPasswordInitializer implements CommandLineRunner {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) {
        Map<String, String> defaultPasswords = Map.of(
                "admin", "admin",
                "lisi", "lisi123",
                "wangwu", "wangwu123"
        );
        defaultPasswords.forEach((username, plainPassword) -> {
            User user = userMapper.selectOne(
                    new LambdaQueryWrapper<User>().eq(User::getUsername, username));
            if (user != null && user.getPasswordHash() == null) {
                user.setPasswordHash(passwordEncoder.encode(plainPassword));
                userMapper.updateById(user);
                log.info("初始化密码: username={}", username);
            }
        });
    }
}
