package com.zxf.ticketdispatcher.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zxf.ticketdispatcher.dto.request.CreateUserRequest;
import com.zxf.ticketdispatcher.dto.request.UpdateUserRequest;
import com.zxf.ticketdispatcher.dto.response.UserResponse;
import com.zxf.ticketdispatcher.entity.User;
import com.zxf.ticketdispatcher.exception.ResourceNotFoundException;
import com.zxf.ticketdispatcher.mapper.EntityMapper;
import com.zxf.ticketdispatcher.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserMapper userMapper;

    @Transactional
    public UserResponse create(CreateUserRequest request) {
        User user = EntityMapper.toEntity(request);
        userMapper.insert(user);
        return EntityMapper.toResponse(user);
    }

    public UserResponse findById(Long id) {
        User user = userMapper.selectById(id);
        if (user == null) {
            throw new ResourceNotFoundException("User", id);
        }
        return EntityMapper.toResponse(user);
    }

    public List<UserResponse> findAll() {
        return userMapper.selectList(null).stream()
                .map(EntityMapper::toResponse)
                .toList();
    }

    @Transactional
    public UserResponse update(Long id, UpdateUserRequest request) {
        User user = userMapper.selectById(id);
        if (user == null) {
            throw new ResourceNotFoundException("User", id);
        }
        EntityMapper.updateEntity(user, request);
        userMapper.updateById(user);
        return EntityMapper.toResponse(user);
    }

    @Transactional
    public void delete(Long id) {
        if (userMapper.selectCount(new LambdaQueryWrapper<User>().eq(User::getId, id)) == 0) {
            throw new ResourceNotFoundException("User", id);
        }
        userMapper.deleteById(id);
    }
}
