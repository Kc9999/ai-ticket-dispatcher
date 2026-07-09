# 智能工单分配系统 — 技术规格说明书

> 版本: v0.2
> 最后更新: 2026-07-09

---

## 1. 项目概述

构建一套 AI 驱动的智能工单分配系统，后端使用 Java + Spring Boot，数据库使用 PostgreSQL，持久层使用 MyBatis Plus，AI 能力通过 LangChain4j 框架对接阿里百炼（DashScope）平台的 LLM 服务。

### Phase 1 目标
- 建立基础数据表（users / tickets）
- 实现工单的创建与列表查询 REST API
- 完成数据库版本化迁移（Flyway）
- 持久层使用 MyBatis Plus（取代 JPA/Hibernate）

---

## 2. 技术栈

| 层面       | 技术 / 框架                         | 版本 / 说明                        |
| ---------- | ----------------------------------- | ---------------------------------- |
| 语言       | Java                                | 21                                 |
| 主框架     | Spring Boot                         | 4.1.0 (Web + Validation)           |
| 数据库     | PostgreSQL                          | 16.x，数据库名 `ticket_dispatcher` |
| 持久层     | MyBatis Plus                        | 3.5.17 (spring-boot4-starter)      |
| 迁移工具   | Flyway                              | 社区版，手动 @Configuration 管理   |
| AI 框架    | LangChain4j (DashScope 集成)        | Phase 2 引入                        |
| LLM 服务   | 阿里百炼平台 (qwen-max 等)          | API Key 从环境变量读取              |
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

### 3.4 Flyway 迁移脚本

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
├── AiTicketDispatcherApplication.java      -- @MapperScan 启动
├── config/
│   ├── WebConfig.java                      -- CORS 跨域配置
│   ├── FlywayConfig.java                   -- 手动 Flyway + BeanFactoryPostProcessor
│   └── DatabaseMetaObjectHandler.java      -- MyBatis Plus 审计时间戳自动填充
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
│       └── PagedResponse.java
├── entity/
│   ├── Ticket.java                         -- @TableName, @TableId, @TableField
│   └── User.java
├── enums/
│   ├── TicketStatus.java
│   ├── TicketPriority.java
│   └── TicketCategory.java
├── exception/
│   ├── GlobalExceptionHandler.java
│   └── ResourceNotFoundException.java
├── mapper/
│   ├── EntityMapper.java                   -- Entity ↔ DTO 转换
│   ├── TicketMapper.java                   -- BaseMapper<Ticket>
│   └── UserMapper.java                     -- BaseMapper<User>
└── service/
    ├── TicketService.java                  -- LambdaQueryWrapper 动态查询 + Page 分页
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
