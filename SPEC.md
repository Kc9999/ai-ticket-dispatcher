# 智能工单分配系统 — 技术规格说明书

> 版本: v1.3
> 最后更新: 2026-07-10

---

## 1. 项目概述

构建一套 AI 驱动的智能工单分配系统，后端使用 Java + Spring Boot，数据库使用 PostgreSQL，持久层使用 MyBatis Plus，AI 能力通过 LangChain4j 框架对接阿里百炼（DashScope）平台的 LLM 服务。

### Phase 1 目标
- 建立基础数据表（users / tickets）
- 实现工单的创建与列表查询 REST API
- 完成数据库版本化迁移（Flyway）
- 持久层使用 MyBatis Plus（取代 JPA/Hibernate）
- 引入 SDD（Specification-Driven Development）+ TDD（Test-Driven Development）方法论
- 集成 SpringDoc OpenAPI 3.1.0，提供 Swagger UI 交互式文档
- 建立完整的单元测试 + 集成测试体系
- 引入 Spring Security + JWT 登录认证体系
- 前端登录页 + 路由守卫 + 自动 Token 注入

---

## 2. 技术栈

| 层面       | 技术 / 框架                         | 版本 / 说明                        |
| ---------- | ----------------------------------- | ---------------------------------- |
| 语言       | Java                                | 21                                 |
| 主框架     | Spring Boot                         | 4.1.0 (Web + Validation)           |
| 数据库     | PostgreSQL                          | 16.x，数据库名 `ticket_dispatcher` |
| 持久层     | MyBatis Plus                        | 3.5.17 (spring-boot4-starter)      |
| 迁移工具   | Flyway                              | 社区版，手动 @Configuration 管理   |
| AI 框架    | LangChain4j (OpenAI 兼容模式)      | 1.17.2 (langchain4j-open-ai)       |
| LLM 服务   | 阿里百炼 DashScope (qwen-plus)     | OpenAI 兼容端点, API Key 环境变量   |
| 认证框架  | Spring Security + JWT               | JJWT 0.12.6 (HS256)                |
| API 文档   | SpringDoc OpenAPI                   | 3.0.3 (Swagger UI + /v3/api-docs)  |
| 测试框架   | JUnit 5 + Mockito + AssertJ         | 单元测试 (Service 层)               |
| 集成测试   | Testcontainers                      | 1.21.4 (容器化 PostgreSQL)          |
| 覆盖率     | JaCoCo                              | 0.8.12                             |
| 构建工具   | Maven                               | Wrapper 已内置                      |
| API 风格   | 标准 REST（Controller → Service → Mapper 分层） |

---

## 3. 数据库设计

### 3.1 ER 概览

```
users  1 ──── * tickets
```

### 3.2 users 表

```sql
CREATE TABLE users (
    id         BIGSERIAL    PRIMARY KEY,
    name       VARCHAR(64)  NOT NULL,
    email      VARCHAR(128) NOT NULL UNIQUE,
    role       VARCHAR(32)  NOT NULL DEFAULT 'AGENT',
    created_at TIMESTAMP    NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP    NOT NULL DEFAULT NOW()
);
```

### 3.3 tickets 表

```sql
CREATE TABLE tickets (
    id           BIGSERIAL    PRIMARY KEY,
    title        VARCHAR(256) NOT NULL,
    description  TEXT,
    status       VARCHAR(32)  NOT NULL DEFAULT 'OPEN',
    priority     VARCHAR(16)  NOT NULL DEFAULT 'MEDIUM',
    category     VARCHAR(32)  NOT NULL DEFAULT 'TASK',
    creator_name VARCHAR(64)  NOT NULL,
    assignee_id  BIGINT,
    created_at   TIMESTAMP    NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMP    NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_tickets_assignee FOREIGN KEY (assignee_id) REFERENCES users (id)
);

CREATE INDEX idx_tickets_status     ON tickets (status);
CREATE INDEX idx_tickets_assignee   ON tickets (assignee_id);
CREATE INDEX idx_tickets_created_at ON tickets (created_at DESC);
```

### 3.4 users 表 — 能力字段（V4 新增）

```sql
ALTER TABLE users
    ADD COLUMN IF NOT EXISTS current_load INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS rating      NUMERIC(3,2) NOT NULL DEFAULT 5.0;
```

| 字段         | 类型          | 说明                  |
|-------------|--------------|----------------------|
| current_load | INTEGER      | 当前待处理工单数      |
| rating      | NUMERIC(3,2) | 好评率 (0.00 ~ 5.00) |

### 3.5 assignment_logs 表（V4 新增）

```sql
CREATE TABLE assignment_logs (
    id           BIGSERIAL    PRIMARY KEY,
    ticket_id    BIGINT       NOT NULL REFERENCES tickets(id),
    assignee_id  BIGINT       REFERENCES users(id),
    strategy     VARCHAR(32)  NOT NULL DEFAULT 'AI_MATCH',
    reason       TEXT,
    created_at   TIMESTAMP    NOT NULL DEFAULT NOW()
);
```

### 3.6 assignment_feedback 表（V5 新增）

```sql
CREATE TABLE assignment_feedback (
    id                    BIGSERIAL    PRIMARY KEY,
    ticket_id             BIGINT       NOT NULL REFERENCES tickets(id),
    original_assignee_id  BIGINT       REFERENCES users(id),
    new_assignee_id       BIGINT       REFERENCES users(id),
    reason                TEXT         NOT NULL,
    created_at            TIMESTAMP    NOT NULL DEFAULT NOW()
);
```

| 字段 | 类型 | 说明 |
|------|------|------|
| original_assignee_id | BIGINT | 原处理人（AI/系统分配的）|
| new_assignee_id | BIGINT | 新处理人（人工纠正的）|
| reason | TEXT | 纠正原因，用于后续 Prompt 优化 / 模型微调 |

### 3.7 Flyway 迁移脚本

```
src/main/resources/db/migration/
├── V1__create_users_table.sql
├── V2__create_tickets_table.sql
└── V3__seed_sample_users.sql        -- 用 ON CONFLICT DO NOTHING 保证幂等
```

---

## 4. REST API 设计

### 4.1 基础路径

```
/api/v1/tickets
/api/v1/users
```

### 4.2 工单 API

#### POST `/api/v1/tickets` — 创建工单

**Request Body:**
```json
{
  "title": "登录页面样式异常",
  "description": "移动端登录按钮被遮住了",
  "priority": "HIGH",
  "category": "BUG",
  "creatorName": "张三",
  "assigneeId": 2
}
```

**Response (201 Created):**
```json
{
  "id": 1,
  "title": "登录页面样式异常",
  "description": "移动端登录按钮被遮住了",
  "status": "OPEN",
  "priority": "HIGH",
  "category": "BUG",
  "creatorName": "张三",
  "assigneeId": 2,
  "assigneeName": "李四",
  "assignmentStrategy": "AI_MATCH",
  "createdAt": "2026-07-09T20:00:00",
  "updatedAt": "2026-07-09T20:00:00"
}
```

#### GET `/api/v1/tickets` — 列出工单（支持筛选 + 分页）

| Query 参数 | 类型     | 说明                                    |
| ---------- | -------- | --------------------------------------- |
| status     | String   | 筛选状态 (OPEN / IN_PROGRESS / ...)     |
| priority   | String   | 筛选优先级                              |
| category   | String   | 筛选分类                                |
| assigneeId | Long     | 按处理人筛选                            |
| keyword    | String   | 标题模糊搜索（大小写不敏感）            |
| page       | Integer  | 页码，从 0 开始，默认 0                  |
| size       | Integer  | 每页条数，默认 20                        |
| sort       | String   | 排序字段，默认 `createdAt,desc`          |

**Response (200 OK):**
```json
{
  "content": [ ... ],
  "page": 0,
  "size": 20,
  "totalElements": 42,
  "totalPages": 3
}
```

#### GET `/api/v1/tickets/{id}` — 查单个工单

#### PUT `/api/v1/tickets/{id}` — 更新工单

#### PUT `/api/v1/tickets/{id}/reassign` — 人工纠偏

| Body 参数 | 类型 | 说明 |
|-----------|------|------|
| newAssigneeId | Long | 新处理人 ID |
| reason | String | 纠正原因，会记录到反馈表 |

**数据回流链路：**
```
PUT /api/v1/tickets/{id}/reassign
  -> 更新工单 assigneeId
  -> 原处理人 load-1，新处理人 load+1
  -> 记录 assignment_log (MANUAL_REASSIGN)
  -> 记录 assignment_feedback (original / new / reason)
```

#### PUT `/api/v1/tickets/{id}/status` — 状态流转

| Body 参数 | 类型 | 说明 |
|-----------|------|------|
| status | String | 目标状态: OPEN → IN_PROGRESS → RESOLVED → CLOSED |

**状态机规则:**
- OPEN 只能转为 IN_PROGRESS
- IN_PROGRESS 只能转为 RESOLVED
- RESOLVED 只能转为 CLOSED
- CLOSED 终态，不能变更
- 不能逆向流转，不能跳过中间状态

**权限:** 客服仅操作自己的工单，管理员可操作全部

#### GET `/api/v1/tickets/{id}/logs` — 工单操作日志

返回按时间倒序排列的分配/状态变更历史记录（assignment_logs 表）。

#### DELETE `/api/v1/tickets/{id}` — 删除工单

#### PUT `/api/v1/tickets/{id}/status` — 状态流转

| Body 参数 | 类型 | 说明 |
|-----------|------|------|
| status | String | 目标状态: OPEN → IN_PROGRESS → RESOLVED → CLOSED |

**状态机规则:** OPEN (→ IN_PROGRESS) → RESOLVED → CLOSED (终态)，不可逆序，不可跳过。

#### GET `/api/v1/tickets/{id}/logs` — 工单操作日志

返回按时间倒序的分配/状态变更历史。

### 4.3 客服工作台 API

#### GET `/api/v1/agents/me/stats` — 个人工作台统计

返回当前登录客服的负载、评分、各状态工单计数、近 7 天新增数。

**Response:**
```json
{
  "userId": 2,
  "userName": "李四",
  "currentLoad": 3,
  "rating": 4.8,
  "overloaded": false,
  "totalAssigned": 10,
  "openCount": 2,
  "inProgressCount": 3,
  "resolvedCount": 4,
  "closedCount": 1,
  "recentAssigned": 5
}
```

### 4.4 用户 API（基础 CRUD）

#### POST `/api/v1/users`
#### GET `/api/v1/users`
#### GET `/api/v1/users/{id}`
#### PUT `/api/v1/users/{id}`
#### DELETE `/api/v1/users/{id}`

---

## 5. 项目结构

```
src/main/java/com/zxf/ticketdispatcher/
├── AiTicketDispatcherApplication.java      -- @MapperScan 启动
├── config/
│   ├── WebConfig.java                      -- CORS 跨域配置
│   ├── FlywayConfig.java                   -- 手动 Flyway + BeanFactoryPostProcessor
│   ├── DatabaseMetaObjectHandler.java      -- MyBatis Plus 审计时间戳自动填充
│   ├── DashScopeConfig.java                -- DashScope ChatModel bean (qwen-plus)
│   ├── SecurityConfig.java                  -- Spring Security (BCrypt + JWT Filter + CORS)
│   ├── UserPasswordInitializer.java         -- 首次启动自动初始化用户密码
│   └── OpenApiConfig.java                  -- SpringDoc OpenAPI 元信息配置
├── auth/
│   ├── JwtUtil.java                      -- JWT 生成/解析 (JJWT HS256)
│   └── JwtAuthFilter.java                -- JWT 认证过滤器
├── controller/
│   ├── AuthController.java                -- 登录 (POST /login) / 当前用户 (GET /me)
│   ├── RootController.java                  -- API 信息索引 (GET /)
│   ├── TicketController.java               -- @Tag + @Operation 注解
│   └── UserController.java                 -- @Tag + @Operation 注解
├── dto/
│   ├── request/
│   │   ├── CreateTicketRequest.java
│   │   ├── UpdateTicketRequest.java
│   │   ├── CreateUserRequest.java
│   │   └── UpdateUserRequest.java
│   └── response/
│       ├── TicketResponse.java
│       ├── UserResponse.java
│       └── PagedResponse.java
├── entity/
│   ├── Ticket.java                         -- @TableName, @TableId, @TableField
│   ├── User.java                           -- 含 currentLoad / rating 字段
│   └── AssignmentLog.java                  -- 分配日志实体
├── enums/
│   ├── TicketStatus.java
│   ├── TicketPriority.java
│   └── TicketCategory.java
├── exception/
│   ├── GlobalExceptionHandler.java
│   └── ResourceNotFoundException.java
├── mapper/
│   ├── EntityMapper.java                   -- Entity ↔ DTO 转换
│   ├── AssignmentFeedbackMapper.java           -- 反馈表 Mapper
│   ├── TicketMapper.java                   -- BaseMapper<Ticket>
│   ├── UserMapper.java                     -- BaseMapper<User>
│   └── AssignmentLogMapper.java            -- BaseMapper<AssignmentLog>
└── service/
    ├── TicketService.java                  -- LambdaQueryWrapper 动态查询 + Page 分页
    ├── UserService.java
    └── ai/
        ├── TicketAiService.java             -- AI 工单分析: 优先级分类建议 + 处理人推荐
        └── AiTicketSuggestion.java          -- AI 返回结果 POJO + JSON 解析
```

```
src/main/resources/
├── application.yaml
└── db/migration/
    ├── V1__create_users_table.sql
    ├── V2__create_tickets_table.sql
    └── V3__seed_sample_users.sql
```

```
src/test/java/com/zxf/ticketdispatcher/
├── service/
│   ├── TicketServiceTest.java               -- 13 个单元测试 (手动分配 + 自动分配三条路径)
│   ├── UserServiceTest.java                 -- 10 个单元测试
│   ├── ai/
│   │   └── TicketAiServiceTest.java         -- 6 个单元测试 (Mock ChatModel)
│   └── assignment/
│       └── AssignmentEngineTest.java        -- 8 个单元测试 (AI_MATCH / LOAD_BALANCE / FALLBACK / 边界)
└── integration/
    └── TicketIntegrationTest.java           -- Testcontainers 端到端集成测试

docs/
└── openapi.json                             -- 自动生成的 OpenAPI 3.1.0 规格文件
```

---

## 6. 依赖管理（pom.xml 核心项）

```xml
<!-- Web -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-web</artifactId>
</dependency>

<!-- Bean Validation -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-validation</artifactId>
</dependency>

<!-- MyBatis Plus (Spring Boot 4.x 兼容) -->
<dependency>
    <groupId>com.baomidou</groupId>
    <artifactId>mybatis-plus-spring-boot4-starter</artifactId>
    <version>3.5.17</version>
</dependency>

<!-- PostgreSQL -->
<dependency>
    <groupId>org.postgresql</groupId>
    <artifactId>postgresql</artifactId>
    <scope>runtime</scope>
</dependency>

<!-- Flyway -->
<dependency>
    <groupId>org.flywaydb</groupId>
    <artifactId>flyway-core</artifactId>
</dependency>
<dependency>
    <groupId>org.flywaydb</groupId>
    <artifactId>flyway-database-postgresql</artifactId>
</dependency>

<!-- LangChain4j (Phase 2 AI 集成) -->
<dependency>
    <groupId>dev.langchain4j</groupId>
    <artifactId>langchain4j-core</artifactId>
    <version>1.17.2</version>
</dependency>
<dependency>
    <groupId>dev.langchain4j</groupId>
    <artifactId>langchain4j-open-ai</artifactId>
    <version>1.17.2</version>
</dependency>

<!-- SpringDoc OpenAPI（SDD 核心依赖） -->
<dependency>
    <groupId>org.springdoc</groupId>
    <artifactId>springdoc-openapi-starter-webmvc-ui</artifactId>
    <version>3.0.3</version>
</dependency>
```

<!-- 测试 -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-test</artifactId>
    <scope>test</scope>
</dependency>
<dependency>
    <groupId>org.testcontainers</groupId>
    <artifactId>postgresql</artifactId>
    <scope>test</scope>
    <version>1.21.4</version>
</dependency>

> **Phase 2 将追加**: langchain4j-core, langchain4j-dashscope

---

## 7. 环境配置（application.yaml）

```yaml
spring:
  application:
    name: ai-ticket-dispatcher
  datasource:
    url: jdbc:postgresql://localhost:5432/ticket_dispatcher
    username: sun
    password:
server:
  port: 8180

mybatis-plus:
  configuration:
    map-underscore-to-camel-case: true
    log-impl: org.apache.ibatis.logging.stdout.StdOutImpl
  global-config:

logging:
  level:
    com.zxf.ticketdispatcher: DEBUG
  pattern:
    console: "%d{HH:mm:ss.SSS} [%thread] %-5level %logger{36} - %msg%n"
    db-config:
      id-type: auto

springdoc:
  swagger-ui:
    path: /swagger-ui.html
  api-docs:
    path: /v3/api-docs
```

> Flyway 通过 `FlywayConfig.java` 手动管理，不在 yaml 中配置。

---

## 8. 质量要求

- **API 校验**: 使用 `@Valid` + Jakarta Bean Validation，title 不能为空，priority / category / status 枚举校验
- **异常统一处理**: `@RestControllerAdvice` 全局兜底，返回 `{ "code": xxx, "message": "...", "timestamp": "..." }`
- **分页**: 使用 MyBatis Plus `Page<T>` + `selectCount` 手动计算总数（MyBatis Plus 3.5.x 移除了 PaginationInnerInterceptor）
- **审计字段**: `created_at`/`updated_at` 由 `DatabaseMetaObjectHandler`（MyBatis Plus MetaObjectHandler）自动填充
- **关联查询**: User 和 Ticket 之间不建 ORM 关联，`assigneeId` 作为普通字段存储，`assigneeName` 通过 Service 层 `userMapper.selectById()` 查询填充
- **DB 迁移幂等**: V3 示例数据使用 `ON CONFLICT DO NOTHING` 防止重复启动时报错
- **日志体系**: Service 层使用 @Slf4j，INFO 记录增删改、DEBUG 记录查询、WARN 记录预期异常；全局异常处理器按异常类型分级记录
- **API 文档**: 所有 Controller 使用 @Tag / @Operation / @ApiResponse 注解，所有 DTO 使用 @Schema 注解；Swagger UI 可通过 /swagger-ui.html 访问
- **OpenAPI 规格**: /v3/api-docs 端点输出 OpenAPI 3.1.0 JSON，每次注解变更后通过 curl 拉取并存至 docs/openapi.json

---

## 9. SDD + TDD 开发方法论

### 9.1 SDD（Specification-Driven Development）

项目采用 Spec-Driven 开发流程：

1. **SPEC.md** 作为活的规格文档，记录 API 合约、数据模型、配置约定
2. **SpringDoc OpenAPI** 从代码注解自动生成可机器验证的 API 规格（docs/openapi.json）
3. **每次逻辑改动必须同步更新 SPEC.md**——包括版本号、变更章节、新增配置项
4. SPEC.md v0.3 开始记录 SDD/TDD 实践本身

### 9.2 TDD（Test-Driven Development）

测试分层：

| 层级 | 技术 | 覆盖范围 |
|------|------|----------|
| 单元测试 | JUnit 5 + Mockito + AssertJ | Service 层业务逻辑，Mock Mapper |
| 集成测试 | Testcontainers + @SpringBootTest | 真实 PG 容器 + 完整 HTTP 请求链路 |
| 覆盖率 | JaCoCo | ./mvnw jacoco:report → target/site/jacoco/ |

测试编写规范：
- 每个 Service 对应一个 *ServiceTest，使用 @Nested + @DisplayName 组织用例
- 必须覆盖：正常路径、资源不存在异常、参数边界
- 集成测试放在 integration/ 包下，使用 @DynamicPropertySource 注入容器数据源

### 9.3 当前测试覆盖

```
TicketServiceTest      — 27 tests, 全绿
UserServiceTest        — 10 tests, 全绿
TicketAiServiceTest    —  6 tests, 全绿
AssignmentEngineTest   —  8 tests, 全绿
AgentServiceTest       —  4 tests, 全绿
TicketIntegrationTest  —  4 scenarios (需 Docker 环境)

总计: 57 个单元测试全绿
```

---

## 10. Phase 2 — AI 智能分配

### 10.1 已完成（v0.4）

- ✅ LangChain4j 1.17.2 集成: langchain4j-core + langchain4j-open-ai
- ✅ DashScopeConfig: ChatModel bean 配置，指向百炼 OpenAI 兼容端点 (`dashscope.aliyuncs.com/compatible-mode/v1`)
- ✅ TicketAiService: 工单优先级/分类 AI 建议 + 处理人智能推荐
- ✅ AiTicketSuggestion: AI 响应 POJO，含 JSON 解析和 fallback 逻辑
- ✅ TicketAiServiceTest: 6 个单元测试全绿（Mock ChatModel）

### 10.2 AI 服务接口

**TicketAiService.suggest(Ticket)** → AiTicketSuggestion
- 输入: 工单标题 + 描述
- 输出: `{ priority, category, reason }`
- 模型: qwen-plus, temperature=0.3, maxTokens=2048
- Fallback: MEDIUM / TASK

**TicketAiService.suggestAssignee(Ticket, List<User>)** → UserResponse
- 输入: 工单 + 候选处理人列表
- 输出: 推荐的处理人（含姓名和角色）
- 推荐维度: 工单紧急程度、处理人角色、领域匹配

### 10.3 已实现（v0.5）

- ✅ Flyway V4: users 表加 current_load / rating 字段，新建 assignment_logs 表
- ✅ AssignmentEngine: 三级分配策略（AI_MATCH → LOAD_BALANCE → FALLBACK）
- ✅ AssignmentResult: 分配结果封装（处理人 + 策略 + 理由）
- ✅ TicketService.create() 改造: 自动分配链路 — AI 分析 → 分配引擎 → @Transactional 事务写入（工单 + 负载 + 日志）
- ✅ AssignmentEngineTest: 8 个单元测试覆盖全部策略和边界条件
- ✅ TicketServiceTest.create(): 5 个 create 测试（手动 2 + 自动 3）

### 10.4 前端项目

前端使用 React + Vite + Ant Design，独立项目位于 `ticket-dispatcher-ui/`。

```
src/
├── api/              # axios 实例 + API 封装
│   ├── client.js
│   ├── ticket.js
│   ├── user.js
│   └── assignment.js
├── components/       # Layout 布局
├── pages/
│   ├── CreateTicket.jsx   # 新建工单
│   ├── TicketList.jsx     # 工单表格列表
│   ├── TicketDetail.jsx   # 工单详情 + 纠偏弹窗
│   └── AgentDashboard.jsx # 客服负载看板
└── App.jsx           # 路由
```

### 10.5 分配策略追踪

工单创建时，分配引擎的策略（AI_MATCH / LOAD_BALANCE / FALLBACK / MANUAL）被写入 `assignment_logs` 表。
查询工单时，`TicketService.populateAssignmentStrategy()` 从该表最后一条日志回填 `assignmentStrategy` 到工单响应中。
前端据此展示 🧠 AI 自动分配图标：

```
assignmentStrategy && assignmentStrategy !== "MANUAL"
  → 显示 AI 图标
```

### 10.5 分配引擎算法

```
POST /api/v1/tickets
  │
  ├─ assigneeId != null → 手动模式（原有逻辑 + 负载+1 + 日志）
  │
  └─ assigneeId == null → 自动模式
        │
        ├─ AI 分析: suggest(priority, category)
        ├─ AI 推荐: suggestAssignee(ticket, agents)
        │
        └─ AssignmentEngine.assign(agents, aiAssigneeId)
              │
              ├─ AI_MATCH: AI 推荐的人未满载 → 直接命中
              ├─ LOAD_BALANCE: 未满载的人中按负载升序 + 好评率降序
              └─ FALLBACK: 全员满载 → 选负载最低的兜底
```

### 10.5 登录认证体系（v1.0 实现）

- Spring Security: SecurityFilterChain + BCryptPasswordEncoder + CORS
- JJWT 0.12.6: HS256 签名, 24h 过期
- JwtAuthFilter: OncePerRequestFilter，从 Authorization header 提取 Token
- AuthController: POST /api/v1/auth/login + GET /api/v1/auth/me
- AuthService: 用户名密码验证 + JWT 生成
- Flyway V6: users 表追加 username + password_hash 列
- 前端 AuthContext: localStorage 存储 Token，自动注入请求头
- 前端 LoginPage: 表单登录 + 错误提示 + 登录成功跳转
- 前端 PrivateRoute: 未登录重定向到 /login
- 前端 Layout: 右上角用户信息 + 退出登录

### 10.6 人工纠偏与反馈闭环（v0.7 实现）

- Flyway V5: assignment_feedback 反馈表
- AssignmentFeedback 实体 + Mapper
- PUT /api/v1/tickets/{id}/reassign: 纠偏 API
- 纠偏数据回流：原处理人 -> 新处理人 + 纠正原因 写入 assignment_feedback
- 原处理人 load-1，新处理人 load+1
- GET /api/v1/users/stats: 负载看板数据接口
- 前端工单详情页：标题可点击、详情展示分配信息、纠偏弹窗
- 前端客服负载看板：卡片式可视化 + 满载告警 + 统计面板

### 10.6 数据统计看板（v0.8 实现）

- ✅ StatsService + GET /api/v1/stats/overview: 系统统计概览
- ✅ ECharts 可视化: AI 准确率仪表盘、策略分布饼图、状态分布饼图、负载柱状图、每日趋势折线图
- ✅ 统计概要面板: 总工单/待处理/处理中/已解决/AI分配/人工纠偏
- ✅ AgentCard 组件提取重构

### 10.7 代码优化与工程基建（v0.9 实现）

- P0: StatsService 改成 SQL 聚合查询（GROUP BY 替代全表扫描）
- P0: TicketAiService 增加 retry 重试机制（最多 3 次，指数退避）
- P1: EntityMapper.updateEntity assigneeId 耦合解耦
- P1: ECharts 5 个图表组件提取（AccuracyGauge / StrategyPie / StatusPie / LoadBar / TrendLine）
- P1: 前端 API 请求耗时追踪（>500ms 日志告警）
- P1: TicketList 空状态处理
- P2: application-dev.yaml / application-prod.yaml Profile 隔离
- P2: spring-boot-starter-actuator 健康检查
- P2: 前后端 .editorconfig 统一格式化
- P2: StatsPage Skeleton 骨架屏加载

### 10.9 子阶段 B — 工单流转闭环（v1.1 完成）

- ✅ PUT /api/v1/tickets/{id}/status — 状态流转端点
- ✅ 状态机校验: OPEN → IN_PROGRESS → RESOLVED → CLOSED（不可逆序，不可跳过）
- ✅ 枚举值合法性校验（无效状态值拒绝）
- ✅ 同状态重复提交拒绝
- ✅ assignment_logs 记录 STATUS_CHANGE 日志（含 oldStatus -> newStatus 迁移信息）
- ✅ GET /api/v1/tickets/{id}/logs — 工单操作时间线
- ✅ 权限控制: 客服仅操作自己的工单，管理员可操作全部
- ✅ TicketServiceTest: 12 个新增测试（10 transition + 2 getLogs），全部通过

### 10.10 子阶段 C — 个人工作台与客服闭环（v1.2 完成）

- ✅ AgentStatsResponse DTO: 个人工作台统计数据结构
- ✅ AgentService.getMyStats(): 按 assigneeId 聚合各状态工单计数 + 负载/评分/满载检测 + 近 7 日新增
- ✅ AgentController: GET /api/v1/agents/me/stats
- ✅ AgentServiceTest: 4 个单元测试（正常/满载/null 默认值/用户不存在），全部通过

### 10.11 权限加固 + 前端完善（v1.3 完成）

- ✅ TicketService.findAll() AGENT 数据范围限制: 无筛选时自动限定（自己的工单 + 未分配）
- ✅ AGENT 试图查看其他客服工单 → 拒绝
- ✅ TicketController.list() 注入 Authentication 传给 Service
- ✅ 前端 api/agent.js: getMyStats() 对接 GET /api/v1/agents/me/stats
- ✅ 前端 TicketList: Tab 切换（全部 / 我的工单 / 未分配）— ADMIN 只有全部
- ✅ 前端 TicketList: 顶部个人统计卡片（负载/好评率/待处理数/近7日新增）
- ✅ 前端 TicketList: 每行快捷操作按钮（开始处理→标记解决→关闭）
- ✅ 前端: 自己的工单标题加粗 + 处理人标注"(我)"
- ✅ 前端 App.jsx: 包裹 AntApp 支持 useApp() 消息提示

### 10.12 待实现

- 处理人技能标签体系（按工单分类匹配专业领域）
- TicketDetail 页 Timeline 组件（调用 /{id}/logs）
- 分配反馈数据的可视化分析

---

## 11. 开发启动步骤

```bash
# 1. 确认 PostgreSQL 运行中
pg_isready

# 2. 确认数据库存在
psql -l | grep ticket_dispatcher

# 3. 构建并启动
./mvnw spring-boot:run

# 4. 验证 API
curl -s http://localhost:8180/api/v1/tickets | jq .
```
