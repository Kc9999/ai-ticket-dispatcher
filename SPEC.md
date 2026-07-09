# 智能工单分配系统 — 技术规格说明书

> 版本: v0.1 (Phase 1)
> 最后更新: 2026-07-09

---

## 1. 项目概述

构建一套 AI 驱动的智能工单分配系统，后端使用 Java + Spring Boot，数据库使用 PostgreSQL，AI 能力通过 LangChain4j 框架对接阿里百炼（DashScope）平台的 LLM 服务。

### Phase 1 目标
- 建立基础数据表（users / tickets）
- 实现工单的创建与列表查询 REST API
- 完成数据库版本化迁移（Flyway）

---

## 2. 技术栈

| 层面       | 技术 / 框架                         | 版本 / 说明                        |
| ---------- | ----------------------------------- | ---------------------------------- |
| 语言       | Java                                | 21                                 |
| 主框架     | Spring Boot                         | 4.1.0 (Web + JPA + Validation)     |
| 数据库     | PostgreSQL                          | 16.x，数据库名 `ticket_dispatcher` |
| ORM        | Spring Data JPA / Hibernate         | Spring Boot 自动配                   |
| 迁移工具   | Flyway                              | 社区版，SQL 脚本管理               |
| AI 框架    | LangChain4j (DashScope 集成)        | Phase 2 引入                        |
| LLM 服务   | 阿里百炼平台 (qwen-max 等)          | API Key 从环境变量读取              |
| 构建工具   | Maven                               | Wrapper 已内置                      |
| API 风格   | 标准 REST（Controller → Service → Repository 分层） |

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

| 字段       | 类型         | 约束                       | 说明                          |
| ---------- | ------------ | -------------------------- | ----------------------------- |
| id         | BIGSERIAL    | PK                         | 自增主键                      |
| name       | VARCHAR(64)  | NOT NULL                   | 用户名 / 处理人姓名           |
| email      | VARCHAR(128) | NOT NULL, UNIQUE           | 邮箱，唯一标识                |
| role       | VARCHAR(32)  | NOT NULL, DEFAULT 'AGENT'  | 角色: ADMIN / AGENT / MANAGER |
| created_at | TIMESTAMP    | NOT NULL, DEFAULT NOW()    | 创建时间                      |
| updated_at | TIMESTAMP    | NOT NULL, DEFAULT NOW()    | 更新时间                      |

### 3.3 tickets 表

```sql
CREATE TABLE tickets (
    id          BIGSERIAL    PRIMARY KEY,
    title       VARCHAR(256) NOT NULL,
    description TEXT,
    status      VARCHAR(32)  NOT NULL DEFAULT 'OPEN',
    priority    VARCHAR(16)  NOT NULL DEFAULT 'MEDIUM',
    category    VARCHAR(32)  NOT NULL DEFAULT 'TASK',
    creator_name VARCHAR(64) NOT NULL,
    assignee_id BIGINT,
    created_at  TIMESTAMP    NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMP    NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_tickets_assignee FOREIGN KEY (assignee_id) REFERENCES users (id)
);

CREATE INDEX idx_tickets_status      ON tickets (status);
CREATE INDEX idx_tickets_assignee    ON tickets (assignee_id);
CREATE INDEX idx_tickets_created_at  ON tickets (created_at DESC);
```

| 字段         | 类型          | 约束                       | 说明                                              |
| ------------ | ------------- | -------------------------- | ------------------------------------------------- |
| id           | BIGSERIAL     | PK                         | 自增主键                                          |
| title        | VARCHAR(256)  | NOT NULL                   | 工单标题                                          |
| description  | TEXT          | 可空                        | 详细描述                                          |
| status       | VARCHAR(32)   | NOT NULL, DEFAULT 'OPEN'   | OPEN / IN_PROGRESS / RESOLVED / CLOSED            |
| priority     | VARCHAR(16)   | NOT NULL, DEFAULT 'MEDIUM' | LOW / MEDIUM / HIGH / CRITICAL                    |
| category     | VARCHAR(32)   | NOT NULL, DEFAULT 'TASK'   | BUG / FEATURE / SUPPORT / TASK                    |
| creator_name | VARCHAR(64)   | NOT NULL                   | 提单人（文字记录，不建 FK）                       |
| assignee_id  | BIGINT        | 可空, FK → users(id)       | 当前处理人，AI 分配目标，可空表示尚未分配         |
| created_at   | TIMESTAMP     | NOT NULL, DEFAULT NOW()    | 创建时间                                          |
| updated_at   | TIMESTAMP     | NOT NULL, DEFAULT NOW()    | 更新时间                                          |

### 3.4 Flyway 迁移脚本

```
src/main/resources/db/migration/
├── V1__create_users_table.sql
├── V2__create_tickets_table.sql
└── V3__seed_sample_users.sql        -- 可选，初始化示例处理人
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
  "creatorName": "张三"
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
  "assigneeId": null,
  "assigneeName": null,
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
| keyword    | String   | 标题模糊搜索                            |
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

#### PUT `/api/v1/tickets/{id}` — 更新工单（全量更新）

#### DELETE `/api/v1/tickets/{id}` — 删除工单

### 4.3 用户 API（基础 CRUD）

#### POST `/api/v1/users`
#### GET `/api/v1/users`
#### GET `/api/v1/users/{id}`
#### PUT `/api/v1/users/{id}`
#### DELETE `/api/v1/users/{id}`

---

## 5. 项目结构

```
src/main/java/com/zxf/ticketdispatcher/
├── AiTicketDispatcherApplication.java
├── config/
│   └── WebConfig.java                   -- CORS 等全局配置
├── controller/
│   ├── TicketController.java
│   └── UserController.java
├── dto/
│   ├── request/
│   │   ├── CreateTicketRequest.java
│   │   ├── UpdateTicketRequest.java
│   │   ├── CreateUserRequest.java
│   │   └── UpdateUserRequest.java
│   └── response/
│       ├── TicketResponse.java
│       ├── UserResponse.java
│       └── PagedResponse.java           -- 通用分页包装
├── entity/
│   ├── Ticket.java
│   └── User.java
├── enums/
│   ├── TicketStatus.java
│   ├── TicketPriority.java
│   └── TicketCategory.java
├── exception/
│   ├── GlobalExceptionHandler.java
│   └── ResourceNotFoundException.java
├── mapper/
│   └── EntityMapper.java                -- Entity ↔ DTO 转换（手写或 MapStruct）
├── repository/
│   ├── TicketRepository.java
│   └── UserRepository.java
└── service/
    ├── TicketService.java
    └── UserService.java
```

```
src/main/resources/
├── application.yaml
└── db/migration/
    ├── V1__create_users_table.sql
    ├── V2__create_tickets_table.sql
    └── V3__seed_sample_users.sql
```

---

## 6. 依赖管理（pom.xml 新增项）

```xml
<!-- Web -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-web</artifactId>
</dependency>

<!-- JPA -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-data-jpa</artifactId>
</dependency>

<!-- Bean Validation -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-validation</artifactId>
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
```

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

  jpa:
    hibernate:
      ddl-auto: validate    # Flyway 管理 DDL，JPA 只做验证
    show-sql: true
    open-in-view: false

  flyway:
    enabled: true
    locations: classpath:db/migration
    baseline-on-migrate: true

server:
  port: 8180
```

---

## 8. 质量要求

- **API 校验**: 使用 `@Valid` + Jakarta Bean Validation，title 不能为空，priority / category / status 枚举校验
- **异常统一处理**: `@RestControllerAdvice` 全局兜底，返回 `{ "code": xxx, "message": "...", "timestamp": "..." }`
- **分页**: 使用 Spring Data `Pageable`，默认每页 20 条，按创建时间降序
- **审计字段**: `created_at`/`updated_at` 由 JPA `@PrePersist`/`@PreUpdate` 自动维护

---

## 9. Phase 2 规划预览（不纳入本期实现）

- 集成 LangChain4j + DashScope（阿里百炼 Qwen 模型）
- AI 自动分配工单（Automatic Ticket Dispatch）
- 工单智能分类与优先级推荐
- 处理人技能标签 / 负载均衡
- 分配结果审核与手动重分配
- 工单流转日志 / 操作记录

---

## 10. 开发启动步骤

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
