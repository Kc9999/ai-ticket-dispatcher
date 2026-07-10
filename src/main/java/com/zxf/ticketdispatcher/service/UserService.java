package com.zxf.ticketdispatcher.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zxf.ticketdispatcher.dto.request.CreateUserRequest;
import com.zxf.ticketdispatcher.dto.request.UpdateUserRequest;
import com.zxf.ticketdispatcher.dto.response.UserResponse;
import com.zxf.ticketdispatcher.dto.response.UserStatsResponse;
import com.zxf.ticketdispatcher.entity.User;
import com.zxf.ticketdispatcher.exception.ResourceNotFoundException;
import com.zxf.ticketdispatcher.mapper.EntityMapper;
import com.zxf.ticketdispatcher.mapper.UserMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public UserResponse create(CreateUserRequest request) {
        log.info("创建用户: name={}, email={}, role={}", request.getName(), request.getEmail(), request.getRole());
        User user = EntityMapper.toEntity(request);

        // 自动生成用户名（取邮箱 @ 前部分，若已存在则追加数字）
        String baseUsername = request.getEmail().substring(0, request.getEmail().indexOf('@'));
        String username = baseUsername;
        int suffix = 1;
        while (userMapper.selectCount(
                new LambdaQueryWrapper<User>().eq(User::getUsername, username)) > 0) {
            username = baseUsername + suffix++;
        }
        user.setUsername(username);

        // 设置默认密码
        user.setPasswordHash(passwordEncoder.encode("password123"));

        userMapper.insert(user);
        log.info("用户创建成功: id={}, email={}, username={}", user.getId(), user.getEmail(), username);
        return EntityMapper.toResponse(user);
    }

    public UserResponse findById(Long id) {
        log.debug("查询用户: id={}", id);
        User user = userMapper.selectById(id);
        if (user == null) {
            log.warn("用户不存在: id={}", id);
            throw new ResourceNotFoundException("User", id);
        }
        return EntityMapper.toResponse(user);
    }

    public List<UserResponse> findAll() {
        log.debug("查询所有用户");
        List<User> raw = userMapper.selectList(null); if (raw == null) return List.of(); List<UserResponse> users = raw.stream()
                .map(EntityMapper::toResponse)
                .toList();
        log.debug("用户列表查询完成: total={}", users.size());
        return users;
    }

    @Transactional
    public UserResponse update(Long id, UpdateUserRequest request) {
        log.info("更新用户: id={}, name={}, email={}, role={}", id, request.getName(), request.getEmail(), request.getRole());
        User user = userMapper.selectById(id);
        if (user == null) {
            log.warn("用户不存在，无法更新: id={}", id);
            throw new ResourceNotFoundException("User", id);
        }
        EntityMapper.updateEntity(user, request);
        if (request.getUsername() != null && !request.getUsername().isBlank()) {
            user.setUsername(request.getUsername());
        }
        if (request.getPassword() != null && !request.getPassword().isBlank()) {
            user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
            log.info("用户密码已重置: id={}", id);
        }
        userMapper.updateById(user);
        log.info("用户更新成功: id={}", id);
        return EntityMapper.toResponse(user);
    }

    public List<UserStatsResponse> findAllStats() {
        log.debug("查询处理人负载统计");
        List<User> users = userMapper.selectList(null);
        if (users == null) return List.of();
        return users.stream()
                .filter(u -> u.getRole() != null)
                .map(u -> {
                    UserStatsResponse r = new UserStatsResponse();
                    r.setId(u.getId());
                    r.setName(u.getName());
                    r.setEmail(u.getEmail());
                    r.setRole(u.getRole());
                    r.setCurrentLoad(u.getCurrentLoad());
                    r.setRating(u.getRating());
                    r.setOverloaded(u.getCurrentLoad() != null && u.getCurrentLoad() >= 5);
                    double score = (5.0 - (u.getCurrentLoad() == null ? 0 : Math.min(u.getCurrentLoad(), 5))) * (u.getRating() == null ? 1.0 : u.getRating() / 5.0);
                    r.setScore(Math.round(score * 100.0) / 100.0);
                    return r;
                })
                .toList();
    }

    @Transactional
    public void delete(Long id) {
        log.info("删除用户: id={}", id);
        if (userMapper.selectCount(new LambdaQueryWrapper<User>().eq(User::getId, id)) == 0) {
            log.warn("用户不存在，无法删除: id={}", id);
            throw new ResourceNotFoundException("User", id);
        }
        userMapper.deleteById(id);
        log.info("用户删除成功: id={}", id);
    }
}
