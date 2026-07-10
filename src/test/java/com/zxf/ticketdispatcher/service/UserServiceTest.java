package com.zxf.ticketdispatcher.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zxf.ticketdispatcher.dto.request.CreateUserRequest;
import com.zxf.ticketdispatcher.dto.request.UpdateUserRequest;
import com.zxf.ticketdispatcher.dto.response.UserResponse;
import com.zxf.ticketdispatcher.entity.User;
import com.zxf.ticketdispatcher.exception.ResourceNotFoundException;
import com.zxf.ticketdispatcher.mapper.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock UserMapper userMapper;
    @Mock PasswordEncoder passwordEncoder;
    @InjectMocks UserService userService;
    @Captor ArgumentCaptor<User> userCaptor;

    private User existingUser;
    private CreateUserRequest createReq;

    @BeforeEach
    void setUp() {
        existingUser = new User();
        existingUser.setId(1L); existingUser.setName("张三"); existingUser.setEmail("zhangsan@example.com");
        existingUser.setUsername("admin"); existingUser.setRole("ADMIN");
        existingUser.setCreatedAt(LocalDateTime.of(2026, 7, 9, 20, 0));
        existingUser.setUpdatedAt(LocalDateTime.of(2026, 7, 9, 20, 0));
        createReq = new CreateUserRequest();
        createReq.setName("新用户"); createReq.setEmail("new@example.com"); createReq.setRole("AGENT");
    }

    @Nested @DisplayName("create()")
    class Create {
        @Test @DisplayName("创建成功")
        void success() {
            when(userMapper.insert(any(User.class))).thenReturn(1);
            UserResponse resp = userService.create(createReq);
            assertThat(resp.getName()).isEqualTo("新用户");
            verify(userMapper).insert(any(User.class));
        }

        @Test @DisplayName("创建失败时抛异常")
        void insertFailed() {
            when(userMapper.insert(any(User.class))).thenThrow(new RuntimeException("DB error"));
            assertThrows(RuntimeException.class, () -> userService.create(createReq));
        }
    }

    @Nested @DisplayName("findById()")
    class FindById {
        @Test @DisplayName("存在时返回")
        void found() {
            when(userMapper.selectById(1L)).thenReturn(existingUser);
            UserResponse resp = userService.findById(1L);
            assertThat(resp.getId()).isEqualTo(1L);
        }
        @Test @DisplayName("不存在时抛异常")
        void notFound() {
            when(userMapper.selectById(999L)).thenReturn(null);
            assertThrows(ResourceNotFoundException.class, () -> userService.findById(999L));
        }
    }

    @Nested @DisplayName("findAll()")
    class FindAll {
        @Test @DisplayName("返回用户列表")
        void success() {
            when(userMapper.selectList(null)).thenReturn(List.of(existingUser));
            List<UserResponse> users = userService.findAll();
            assertThat(users).hasSize(1);
        }
        @Test @DisplayName("无数据时返回空列表")
        void empty() {
            when(userMapper.selectList(null)).thenReturn(null);
            assertThat(userService.findAll()).isEmpty();
        }
    }

    @Nested @DisplayName("update()")
    class Update {
        @Test @DisplayName("更新成功")
        void success() {
            when(userMapper.selectById(1L)).thenReturn(existingUser);
            when(userMapper.updateById(any(User.class))).thenReturn(1);
            UpdateUserRequest req = new UpdateUserRequest();
            req.setName("张三改"); req.setEmail("zhangsan@example.com"); req.setRole("ADMIN");
            UserResponse resp = userService.update(1L, req);
            assertThat(resp.getName()).isEqualTo("张三改");
        }
        @Test @DisplayName("用户不存在时抛异常")
        void notFound() {
            when(userMapper.selectById(999L)).thenReturn(null);
            UpdateUserRequest req = new UpdateUserRequest();
            req.setName("x"); req.setEmail("x@x.com"); req.setRole("AGENT");
            assertThrows(ResourceNotFoundException.class, () -> userService.update(999L, req));
        }
    }

    @Nested @DisplayName("delete()")
    class Delete {
        @Test @DisplayName("删除成功")
        void success() {
            when(userMapper.selectCount(any())).thenReturn(1L);
            userService.delete(1L);
            verify(userMapper).deleteById(1L);
        }
        @Test @DisplayName("用户不存在时抛异常")
        void notFound() {
            when(userMapper.selectCount(any())).thenReturn(0L);
            assertThrows(ResourceNotFoundException.class, () -> userService.delete(999L));
        }
    }

    @Nested @DisplayName("findAllStats()")
    class FindAllStats {
        @Test @DisplayName("返回负载统计")
        void success() {
            existingUser.setCurrentLoad(3);
            existingUser.setRating(4.5);
            when(userMapper.selectList(null)).thenReturn(List.of(existingUser));
            var stats = userService.findAllStats();
            assertThat(stats).hasSize(1);
            assertThat(stats.getFirst().getCurrentLoad()).isEqualTo(3);
        }
    }
}
