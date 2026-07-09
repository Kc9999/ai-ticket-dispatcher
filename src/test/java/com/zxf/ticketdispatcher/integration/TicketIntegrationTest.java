package com.zxf.ticketdispatcher.integration;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zxf.ticketdispatcher.dto.request.CreateTicketRequest;
import com.zxf.ticketdispatcher.dto.request.CreateUserRequest;
import com.zxf.ticketdispatcher.dto.response.TicketResponse;
import com.zxf.ticketdispatcher.dto.response.UserResponse;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.*;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@ActiveProfiles("test")
class TicketIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("ticket_dispatcher_test")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper objectMapper;

    private RestTemplate rest;

    @BeforeEach
    void setUp() {
        rest = new RestTemplate();
    }

    private String url(String path) {
        return "http://localhost:" + port + path;
    }

    // ──────────────────────────────
    //  工单 CRUD 完整流程
    // ──────────────────────────────

    @Test
    @DisplayName("完整 CRUD 流程: 创建 → 查询 → 关键词搜索 → 分页 → 删除")
    void fullCrudFlow() throws Exception {
        // 1. 先创建一个用户作为处理人
        var createUserReq = new CreateUserRequest();
        createUserReq.setName("集成测试处理人");
        createUserReq.setEmail("it-agent@test.com");
        createUserReq.setRole("AGENT");

        HttpEntity<CreateUserRequest> userEntity = new HttpEntity<>(createUserReq);
        ResponseEntity<String> userResp = rest.postForEntity(url("/api/v1/users"), userEntity, String.class);
        assertThat(userResp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        Map<String, Object> userMap = objectMapper.readValue(userResp.getBody(), Map.class);
        Number agentId = (Number) userMap.get("id");
        assertThat(agentId).isNotNull();

        // 2. 创建工单
        var createReq = new CreateTicketRequest();
        createReq.setTitle("集成测试工单");
        createReq.setDescription("Testcontainers 环境下创建的工单");
        createReq.setPriority("HIGH");
        createReq.setCategory("BUG");
        createReq.setCreatorName("测试用户");
        createReq.setAssigneeId(agentId.longValue());

        HttpEntity<CreateTicketRequest> ticketEntity = new HttpEntity<>(createReq);
        ResponseEntity<String> createResp = rest.postForEntity(url("/api/v1/tickets"), ticketEntity, String.class);
        assertThat(createResp.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        Map<String, Object> ticketMap = objectMapper.readValue(createResp.getBody(), Map.class);
        Number ticketId = (Number) ticketMap.get("id");
        assertThat(ticketId).isNotNull();
        assertThat(ticketMap.get("title")).isEqualTo("集成测试工单");
        assertThat(ticketMap.get("status")).isEqualTo("OPEN");
        assertThat(ticketMap.get("assigneeName")).isEqualTo("集成测试处理人");

        // 3. 按 ID 查询
        ResponseEntity<String> getResp = rest.getForEntity(url("/api/v1/tickets/" + ticketId), String.class);
        assertThat(getResp.getStatusCode()).isEqualTo(HttpStatus.OK);

        // 4. 列表 + 状态筛选
        ResponseEntity<String> listResp = rest.getForEntity(
                url("/api/v1/tickets?status=OPEN&page=0&size=10"), String.class);
        assertThat(listResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> pagedMap = objectMapper.readValue(listResp.getBody(), Map.class);
        assertThat(((List<?>) pagedMap.get("content"))).isNotEmpty();
        assertThat(((Number) pagedMap.get("totalElements")).intValue()).isGreaterThanOrEqualTo(1);

        // 5. 关键词搜索
        ResponseEntity<String> searchResp = rest.getForEntity(
                url("/api/v1/tickets?keyword=集成测试"), String.class);
        assertThat(searchResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> searchMap = objectMapper.readValue(searchResp.getBody(), Map.class);
        assertThat(((List<?>) searchMap.get("content"))).isNotEmpty();

        // 6. 更新
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(org.springframework.http.MediaType.APPLICATION_JSON);
        String updateJson = objectMapper.writeValueAsString(Map.of(
                "title", "集成测试工单-已更新",
                "status", "IN_PROGRESS",
                "priority", "HIGH",
                "category", "BUG",
                "creatorName", "测试用户",
                "assigneeId", agentId
        ));
        HttpEntity<String> updateEntity = new HttpEntity<>(updateJson, headers);
        ResponseEntity<String> updateResp = rest.exchange(
                url("/api/v1/tickets/" + ticketId), HttpMethod.PUT, updateEntity, String.class);
        assertThat(updateResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> updatedMap = objectMapper.readValue(updateResp.getBody(), Map.class);
        assertThat(updatedMap.get("status")).isEqualTo("IN_PROGRESS");

        // 7. 删除
        rest.delete(url("/api/v1/tickets/" + ticketId));
        ResponseEntity<String> afterDelete = rest.getForEntity(
                url("/api/v1/tickets/" + ticketId), String.class);
        assertThat(afterDelete.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    // ──────────────────────────────
    //  参数校验
    // ──────────────────────────────

    @Test
    @DisplayName("缺少 title 时应返回 400 Bad Request")
    void missingTitleReturns400() throws Exception {
        var req = Map.of("creatorName", "x");
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(org.springframework.http.MediaType.APPLICATION_JSON);
        HttpEntity<?> entity = new HttpEntity<>(req, headers);

        ResponseEntity<String> resp = rest.postForEntity(url("/api/v1/tickets"), entity, String.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        Map<String, Object> body = objectMapper.readValue(resp.getBody(), Map.class);
        assertThat(body.get("code")).isEqualTo(400);
    }

    // ──────────────────────────────
    //  用户 CRUD
    // ──────────────────────────────

    @Test
    @DisplayName("创建用户并列表查询")
    void createAndListUsers() throws Exception {
        var req = new CreateUserRequest();
        req.setName("列表测试用户");
        req.setEmail("list-test@test.com");
        req.setRole("AGENT");

        HttpEntity<CreateUserRequest> entity = new HttpEntity<>(req);
        ResponseEntity<String> createResp = rest.postForEntity(url("/api/v1/users"), entity, String.class);
        assertThat(createResp.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        ResponseEntity<String> listResp = rest.getForEntity(url("/api/v1/users"), String.class);
        assertThat(listResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        List<?> users = objectMapper.readValue(listResp.getBody(), List.class);
        assertThat(users).isNotEmpty();
    }
}
