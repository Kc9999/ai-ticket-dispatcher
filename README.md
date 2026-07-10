# AI Ticket Dispatcher — 智能工单分配系统

基于 **LangChain4j** + **Spring Boot 4.1** + **阿里百炼 DashScope (qwen-plus)** 的 AI 驱动工单分配系统。工单创建时自动完成 AI 分析 → 分配引擎决策 → 数据持久化全链路，支持人工纠偏与数据回流闭环。

---

## 技术栈

| 层面 | 技术 | 版本 |
|------|------|------|
| 语言 | Java | 21 |
| 主框架 | Spring Boot | 4.1.0 |
| 持久层 | MyBatis Plus | 3.5.17 |
| 数据库 | PostgreSQL | 16.x |
| 迁移工具 | Flyway | 社区版 |
| **AI 框架** | **LangChain4j** | **1.17.2** |
| **LLM 服务** | **阿里百炼 DashScope (qwen-plus)** | OpenAI 兼容端点 |
| API 文档 | SpringDoc OpenAPI | 3.0.3 (Swagger UI) |
| 测试 | JUnit 5 + Mockito + AssertJ + Testcontainers | — |
| 覆盖率 | JaCoCo | 0.8.12 |
| **前端** | **React + Vite + Ant Design** | — |
| **图表** | **ECharts** | — |

`LangChain4j` 是项目的 AI 核心依赖，通过 `langchain4j-open-ai` 模块以 OpenAI 兼容模式接入阿里百炼平台，无需额外引入 DashScope 专用 SDK。

---

## 架构图

```mermaid
graph TD
    User[用户 / 前端]
    subgraph 后端
        Controller[REST Controller]
        TicketSvc[TicketService]
        StatsSvc[StatsService]
        AiSvc[TicketAiService]
        Engine[AssignmentEngine]
    end
    subgraph 数据库
        PG[(PostgreSQL)]
    end
    subgraph AI
        LLM[百炼 DashScope<br/>qwen-plus]
    end

    User -->|POST /tickets| Controller
    Controller --> TicketSvc
    TicketSvc --> AiSvc
    AiSvc -->|suggest()| LLM
    AiSvc -->|suggestAssignee()| LLM
    TicketSvc -->|assign()| Engine
    TicketSvc -->|事务写入| PG
    Controller -->|GET /stats| StatsSvc
    StatsSvc --> PG
    User -->|PUT /tickets/{id}/reassign| Controller
    Controller -->|记录反馈| PG
```

### 核心链路

```
POST /api/v1/tickets (assigneeId = null)
  │
  ├── AI 分析: suggest(priority, category)          ← qwen-plus
  ├── AI 推荐: suggestAssignee(ticket, agents)       ← qwen-plus
  │
  └── AssignmentEngine.assign()
        ├─ AI_MATCH    — AI 推荐命中
        ├─ LOAD_BALANCE — 负载升序 + 好评率降序
        └─ FALLBACK    — 全体满载，降级兜底
              │
              事务写入: ticket + user.load+1 + assignment_log
```

---

## 核心功能

### 1. 自动工单分配
新建工单时未指定处理人，系统自动走 AI 链路：LLM 分析工单内容建议优先级和分类 → 分配引擎按三级策略（AI_MATCH → LOAD_BALANCE → FALLBACK）选出最佳处理人 → 事务内完成写入。

### 2. 人工纠偏与反馈闭环
管理员可在工单详情页重新分配处理人，填写纠正原因。数据写入 `assignment_feedback` 表，记录「原处理人 → 新处理人 + 原因」，用于后续 Prompt 优化或模型微调。

### 3. 可视化负载看板
卡片式展示所有客服的当前负载、好评率、满载状态。支持快速识别系统瓶颈。

### 4. 数据统计
ECharts 仪表盘展示 AI 分配准确率、分配策略分布、工单状态分布、客服负载分布、近 14 天创建趋势。

### 5. 完整 CRUD
工单和用户的创建、查询、更新、删除，支持分页、多条件筛选、关键词搜索、自定义排序。

---

## 快速开始

### 前置条件

- JDK 21+
- PostgreSQL 16+（数据库名 `ticket_dispatcher`）
- 阿里百炼 API Key（环境变量 `DASHSCOPE_API_KEY`）

### 启动后端

```bash
# 1. 确认数据库就绪
pg_isready
psql -l | grep ticket_dispatcher

# 2. 构建并启动（端口 8180）
cd ai-ticket-dispatcher
./mvnw spring-boot:run

# 3. 验证
curl http://localhost:8180/api/v1/tickets
```

### 启动前端

```bash
cd ticket-dispatcher-ui
npm install
npm run dev -- --port 5173
# 浏览器打开 http://localhost:5173
```

### 访问 API 文档

```
http://localhost:8180/swagger-ui.html
http://localhost:8180/v3/api-docs
```

---

## API 概览

| 方法 | 路径 | 说明 |
|------|------|------|
| POST | /api/v1/tickets | 创建工单（支持自动分配） |
| GET | /api/v1/tickets | 分页列表 + 筛选 |
| GET | /api/v1/tickets/{id} | 工单详情 |
| PUT | /api/v1/tickets/{id} | 更新工单 |
| PUT | /api/v1/tickets/{id}/reassign | 人工纠偏 |
| DELETE | /api/v1/tickets/{id} | 删除工单 |
| POST | /api/v1/users | 创建用户 |
| GET | /api/v1/users | 用户列表 |
| GET | /api/v1/users/stats | 负载统计 |
| GET | /api/v1/stats/overview | 系统统计概览 |

---

## 数据库

Flyway 管理 5 个迁移版本：

| 版本 | 内容 |
|------|------|
| V1 | users 表 |
| V2 | tickets 表 |
| V3 | 种子数据（3 个处理人） |
| V4 | 处理人能力字段 (current_load/rating) + assignment_logs |
| V5 | assignment_feedback 反馈表 |

---

## 测试

```bash
# 单元测试（39 个，Mockito）
./mvnw test

# 覆盖率报告
./mvnw jacoco:report
# → target/site/jacoco/index.html

# 集成测试（需 Docker，Testcontainers）
./mvnw test -Dtest='*IntegrationTest'
```

---

## 项目结构

```
src/main/java/com/zxf/ticketdispatcher/
├── config/          # 配置 (Flyway, Web, OpenAPI, DashScope)
├── controller/      # REST 控制器
├── dto/             # 请求/响应 DTO
├── entity/          # MyBatis Plus 实体
├── enums/           # 枚举
├── exception/       # 异常处理
├── mapper/          # 数据映射接口
└── service/         # 业务逻辑
    ├── ai/          # AI 分析服务 (LangChain4j)
    ├── assignment/  # 分配引擎
    └── stats/       # 统计服务
```

```
ticket-dispatcher-ui/
├── src/
│   ├── api/         # API 封装 (axios)
│   ├── components/  # 布局组件
│   └── pages/       # 页面组件
│       ├── CreateTicket.jsx    # 新建工单
│       ├── TicketList.jsx      # 工单列表
│       ├── TicketDetail.jsx    # 工单详情 (纠偏)
│       ├── AgentDashboard.jsx  # 负载看板
│       └── StatsPage.jsx       # 数据统计 (ECharts)
```

---

## Phase 2 路线图

- [x] LangChain4j + DashScope 集成
- [x] AI 自动分配（三级策略）
- [x] 自动分配事务持久化
- [x] 分配策略追踪 (assignment_strategy)
- [x] 客服负载看板
- [x] 人工纠偏 + 反馈闭环
- [x] 数据统计看板 (ECharts)
- [ ] 处理人技能标签体系
- [ ] 工单流转日志 / 生命周期追踪
- [ ] AI 分配结果 A/B 测试
