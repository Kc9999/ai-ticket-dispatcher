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

    @Mock
    UserMapper userMapper;

    @InjectMocks
    UserService userService;

    @Captor
    ArgumentCaptor<User> userCaptor;

    private User existingUser;
    private CreateUserRequest createReq;

    @BeforeEach
    void setUp() {
        existingUser = new User();
        existingUser.setId(1L);
        existingUser.setName("李四");
        existingUser.setEmail("lisi@example.com");
        existingUser.setRole("AGENT");
        existingUser.setCreatedAt(LocalDateTime.of(2026, 7, 9, 20, 0));
        existingUser.setUpdatedAt(LocalDateTime.of(2026, 7, 9, 20, 0));

        createReq = new CreateUserRequest();
        createReq.setName("张三");
        createReq.setEmail("zhangsan@example.com");
        createReq.setRole("AGENT");
    }

    // ──────────────────────────────
    //  create()
    // ──────────────────────────────

    @Nested
    @DisplayName("create()")
    class Create {

        @Test
        @DisplayName("创建成功，返回完整用户信息")
        void success() {
            when(userMapper.insert(any(User.class))).thenReturn(1);

            UserResponse resp = userService.create(createReq);

            assertThat(resp.getName()).isEqualTo("张三");
            assertThat(resp.getEmail()).isEqualTo("zhangsan@example.com");
            assertThat(resp.getRole()).isEqualTo("AGENT");
            verify(userMapper).insert(any(User.class));
        }

        @Test
        @DisplayName("默认 role 为 AGENT")
        void defaultRole() {
            createReq.setRole(null);
            when(userMapper.insert(any(User.class))).thenReturn(1);

            UserResponse resp = userService.create(createReq);

            assertThat(resp.getRole()).isEqualTo("AGENT");
        }
    }

    // ──────────────────────────────
    //  findById()
    // ──────────────────────────────

    @Nested
    @DisplayName("findById()")
    class FindById {

        @Test
        @DisplayName("存在时返回")
        void exists() {
            when(userMapper.selectById(1L)).thenReturn(existingUser);

            UserResponse resp = userService.findById(1L);

            assertThat(resp.getId()).isEqualTo(1L);
            assertThat(resp.getName()).isEqualTo("李四");
            assertThat(resp.getEmail()).isEqualTo("lisi@example.com");
        }

        @Test
        @DisplayName("不存在时抛 ResourceNotFoundException")
        void notFound() {
            when(userMapper.selectById(999L)).thenReturn(null);

            assertThrows(ResourceNotFoundException.class, () -> userService.findById(999L));
        }
    }

    // ──────────────────────────────
    //  findAll()
    // ──────────────────────────────

    @Nested
    @DisplayName("findAll()")
    class FindAll {

        @Test
        @DisplayName("返回全部用户列表")
        void allUsers() {
            User user2 = new User();
            user2.setId(2L);
            user2.setName("王五");
            user2.setEmail("wangwu@example.com");
            user2.setRole("ADMIN");
            user2.setCreatedAt(LocalDateTime.of(2026, 7, 9, 21, 0));
            user2.setUpdatedAt(LocalDateTime.of(2026, 7, 9, 21, 0));

            when(userMapper.selectList(any())).thenReturn(List.of(existingUser, user2));

            List<UserResponse> result = userService.findAll();

            assertThat(result).hasSize(2);
            assertThat(result)
                    .extracting("id", "name", "email", "role")
                    .containsExactly(
                            tuple(1L, "李四", "lisi@example.com", "AGENT"),
                            tuple(2L, "王五", "wangwu@example.com", "ADMIN")
                    );
        }

        @Test
        @DisplayName("无用户时返回空列表")
        void empty() {
            when(userMapper.selectList(any())).thenReturn(List.of());

            List<UserResponse> result = userService.findAll();

            assertThat(result).isEmpty();
        }
    }

    // ──────────────────────────────
    //  update()
    // ──────────────────────────────

    @Nested
    @DisplayName("update()")
    class Update {

        @Test
        @DisplayName("更新成功")
        void success() {
            when(userMapper.selectById(1L)).thenReturn(existingUser);
            when(userMapper.updateById(any(User.class))).thenReturn(1);

            UpdateUserRequest req = new UpdateUserRequest();
            req.setName("李四改");
            req.setEmail("lisi_new@example.com");
            req.setRole("ADMIN");

            UserResponse resp = userService.update(1L, req);

            assertThat(resp.getName()).isEqualTo("李四改");
            assertThat(resp.getEmail()).isEqualTo("lisi_new@example.com");
            assertThat(resp.getRole()).isEqualTo("ADMIN");
            verify(userMapper).updateById(any(User.class));
        }

        @Test
        @DisplayName("用户不存在时抛异常")
        void notFound() {
            when(userMapper.selectById(999L)).thenReturn(null);

            UpdateUserRequest req = new UpdateUserRequest();
            req.setName("x");
            req.setEmail("x@x.com");
            req.setRole("AGENT");

            assertThrows(ResourceNotFoundException.class, () -> userService.update(999L, req));
            verify(userMapper, never()).updateById(any(User.class));
        }
    }

    // ──────────────────────────────
    //  delete()
    // ──────────────────────────────

    @Nested
    @DisplayName("delete()")
    class Delete {

        @Test
        @DisplayName("删除成功")
        void success() {
            when(userMapper.selectCount(any())).thenReturn(1L);

            userService.delete(1L);

            verify(userMapper).deleteById(1L);
        }

        @Test
        @DisplayName("不存在时抛异常")
        void notFound() {
            when(userMapper.selectCount(any())).thenReturn(0L);

            assertThrows(ResourceNotFoundException.class, () -> userService.delete(999L));
            verify(userMapper, never()).deleteById(anyLong());
        }
    }
}
