# CityLink 城市权益与体验平台

CityLink 是一个面向城市本地生活的后端项目：用户可以发现附近体验场地、领取限时权益、异步下单、mock 支付、发布体验内容、关注创作者、查看 Feed、签到成长，并使用 AI 生成行程或商家活动文案。

项目采用 Java + Spring Boot 模块化单体实现，领域命名统一为 CityLink，不复用原点评类项目的包名、接口路径或表名。

## 项目亮点

- **高并发抢权益**：Redis Lua 原子扣库存，一人一单，短期幂等缓存，Kafka 异步建单。
- **缓存治理**：Caffeine + Redis 二级缓存、空值缓存、防穿透 BloomFilter、逻辑过期、Redisson 互斥重建。
- **异步可靠性**：Kafka 事件信封、手动 ack、DLT、消息幂等表、Redis pending buffer、Outbox relay。
- **订单状态机**：异步订单、mock 支付、支付回调幂等、超时关闭任务、唯一索引兜底。
- **Redis 数据结构覆盖**：GEO 附近场地、Bitmap 签到、HyperLogLog UV、Set 共同关注、ZSet Feed 和热榜。
- **可观测与部署**：Actuator、Prometheus、Grafana、Docker Compose、Nginx、k6 压测脚本。
- **AI 降级可用**：支持 OpenAI-compatible API；未配置 API Key 时返回明确降级结果。

## 技术栈

| 类型 | 技术 |
|---|---|
| 后端 | Java 21, Spring Boot 3.5, Spring Web MVC, Spring Security, JWT |
| 数据库 | MySQL 8.4, Flyway, MyBatis-Plus |
| 缓存/并发 | Redis 8, Redisson, Lua, Caffeine |
| 消息 | Apache Kafka 4, Spring Kafka, DLT |
| 稳定性 | Resilience4j, Redis rate limit, idempotency, scheduled compensation |
| 可观测 | Spring Boot Actuator, Micrometer, Prometheus, Grafana |
| 部署 | Docker, Docker Compose, Nginx |
| 测试工具 | frontend/index.html, k6 |

## 目录结构

```text
CityLink
├─ backend/                  # Spring Boot 后端
│  ├─ src/main/java/com/citylink
│  │  ├─ auth/               # OTP 登录与 JWT
│  │  ├─ venue/              # 场地、缓存、附近 GEO、UV/热榜
│  │  ├─ campaign/           # 权益活动、发布、Lua 抢权益
│  │  ├─ order/              # 异步建单、支付、核销
│  │  ├─ content/            # 内容、点赞、评论
│  │  ├─ social/             # 关注、共同关注、Feed
│  │  ├─ growth/             # 签到 Bitmap
│  │  ├─ ai/                 # AI client、额度、缓存、降级
│  │  ├─ message/            # Kafka event envelope
│  │  └─ job/                # pending/outbox/order timeout 补偿任务
│  └─ src/main/resources
│     ├─ db/migration/       # Flyway SQL
│     └─ lua/flash_claim.lua # 秒杀脚本
├─ frontend/index.html       # 简易接口测试页
├─ deploy/                   # docker-compose、nginx、prometheus
├─ scripts/                  # Kafka Topic、seed data、k6 压测
└─ citylink_codex_requirement.md
```

## 核心链路

```mermaid
sequenceDiagram
  participant U as User
  participant API as CityLink API
  participant R as Redis/Lua
  participant K as Kafka
  participant DB as MySQL

  U->>API: POST /api/flash/campaigns/{id}/claim
  API->>R: 校验幂等、库存、是否已领取，并扣减库存
  R-->>API: orderIntentId
  API->>K: flash.claim.accepted
  K->>API: order consumer
  API->>DB: 创建 benefit_order，唯一索引兜底
  U->>API: GET /api/orders/by-intent/{intentId}
  API-->>U: 订单状态
```

## 环境变量

复制 `deploy/.env.example`：

```bash
cd deploy
cp .env.example .env
```

关键配置：

| 变量 | 说明 |
|---|---|
| `CITYLINK_DB_USER` | MySQL 用户 |
| `CITYLINK_DB_PASSWORD` | MySQL 密码 |
| `CITYLINK_JWT_SECRET` | JWT 密钥，生产环境必须替换为 32 字节以上随机值 |
| `CITYLINK_ADMIN_PHONE` | 管理员手机号，默认 `13800000000` |
| `AI_BASE_URL` | OpenAI-compatible API base URL |
| `AI_API_KEY` | AI API Key，不配置则使用降级结果 |
| `AI_MODEL` | AI 模型名 |

## 本地启动

```bash
cd deploy
docker compose up -d --build
```

服务地址：

| 服务 | 地址 |
|---|---|
| 前端测试页 | http://localhost |
| 后端 API | http://localhost:8080 |
| Kafka UI | http://localhost:8088 |
| Prometheus | http://localhost:9090 |
| Grafana | http://localhost:3000 |
| Actuator Prometheus | http://localhost:8080/actuator/prometheus |

Flyway 会自动初始化表结构和 demo 数据：

- demo 场地：`1001`, `1002`, `1003`
- demo 活动：`2001`
- 默认管理员手机号：`13800000000`

开发环境验证码会直接返回在 `devCode` 字段中，便于接口测试。

## 本地编译

如果本机已安装 Maven：

```bash
cd backend
mvn -DskipTests package
```

如果只想用 Docker 构建：

```bash
cd deploy
docker compose build citylink-server
```

## API 快速体验

### 1. 发送验证码

```bash
curl -X POST http://localhost:8080/api/auth/otp/send \
  -H 'Content-Type: application/json' \
  -d '{"phone":"13800000000"}'
```

### 2. 登录

把上一步响应中的 `data.devCode` 替换到 `code`：

```bash
curl -X POST http://localhost:8080/api/auth/otp/login \
  -H 'Content-Type: application/json' \
  -d '{"phone":"13800000000","code":"123456"}'
```

### 3. 查询附近场地

```bash
curl 'http://localhost:8080/api/venues/nearby?cityCode=SHA&categoryId=1&lng=121.47&lat=31.23&radius=5000'
```

### 4. 发布 demo 活动

```bash
curl -X POST http://localhost:8080/api/admin/campaigns/2001/publish \
  -H "Authorization: Bearer TOKEN"
```

### 5. 抢权益

```bash
curl -X POST http://localhost:8080/api/flash/campaigns/2001/claim \
  -H "Authorization: Bearer TOKEN" \
  -H "Idempotency-Key: demo-001" \
  -H 'Content-Type: application/json' \
  -d '{}'
```

### 6. 查询订单并支付

```bash
curl http://localhost:8080/api/orders/by-intent/INTENT_xxx \
  -H "Authorization: Bearer TOKEN"

curl -X POST http://localhost:8080/api/orders/ORDER_xxx/pay/mock \
  -H "Authorization: Bearer TOKEN" \
  -H "Idempotency-Key: pay-demo-001" \
  -H 'Content-Type: application/json' \
  -d '{}'
```

## 主要接口

| 模块 | 接口 |
|---|---|
| 认证 | `POST /api/auth/otp/send`, `POST /api/auth/otp/login` |
| 场地 | `GET /api/venues/{id}`, `GET /api/venues/nearby`, `GET /api/venues/search` |
| 管理场地 | `POST /api/admin/venues`, `POST /api/admin/venues/{id}/refresh-cache` |
| 权益活动 | `GET /api/campaigns/active`, `GET /api/campaigns/{id}` |
| 管理活动 | `POST /api/admin/campaigns`, `POST /api/admin/campaigns/{id}/publish` |
| 抢权益 | `POST /api/flash/campaigns/{id}/claim` |
| 订单支付 | `GET /api/orders/by-intent/{intentId}`, `POST /api/orders/{orderNo}/pay/mock`, `POST /api/payment/mock/callback` |
| 内容 | `POST /api/stories`, `GET /api/stories/{id}`, `POST /api/stories/{id}/like`, `POST /api/stories/{id}/comments` |
| 社交 | `POST /api/social/follow`, `DELETE /api/social/follow`, `GET /api/social/common-follows`, `GET /api/feed` |
| 成长统计 | `POST /api/growth/checkin`, `GET /api/growth/checkin/month`, `GET /api/analytics/hot-venues` |
| AI | `POST /api/ai/trip-plan`, `GET /api/ai/tasks/{taskNo}`, `POST /api/ai/merchant/campaign-copy` |

## Kafka Topic

应用会尝试自动创建核心 Topic。也可以手动执行：

```bash
docker exec -i citylink-kafka bash -s < scripts/init-topics.sh
```

Topic 清单：

- `flash.claim.accepted`
- `order.created`
- `order.paid`
- `order.expire.requested`
- `content.story.published`
- `search.index.venue`
- `search.index.story`
- `ai.task.requested`
- `ai.task.completed`
- `user.behavior.logged`
- `notification.send`
- 每个 Topic 对应一个 `.dlt`

## 压测

先登录管理员并发布活动 `2001`，再运行：

```bash
k6 run -e BASE_URL=http://localhost:8080 -e CAMPAIGN_ID=2001 scripts/k6-flash-claim.js
```

验收重点：

- 库存 100，请求 1000 时，最终订单数不超过 100。
- `benefit_order` 中 `(user_id, campaign_id)` 不重复。
- 同一用户重复抢同一活动不会重复下单。
- 重复 `Idempotency-Key` 返回同一个 `orderIntentId`。

## 部署建议

- 只对公网开放 `80/443/SSH`，不要开放 MySQL、Redis、Kafka。
- Nginx 代理 `/api/` 到后端，前端静态文件由 Nginx 提供。
- 生产环境必须替换 `CITYLINK_JWT_SECRET`、数据库密码和 `AI_API_KEY`。
- 单机演示可以使用当前 Compose；生产建议升级为云 MySQL、云 Redis、Kafka 3 broker、应用多实例。
- 使用 Prometheus 采集 `/actuator/prometheus`，Grafana 展示 JVM、HTTP、Kafka、Redis 指标。

## 安全说明

- 手机号不明文入库，保存 SHA-256 hash。
- 写接口默认需要 JWT；管理接口需要 `ADMIN` 角色。
- `AI_API_KEY`、JWT Secret、数据库密码均通过环境变量读取。
- mock 支付用于演示状态机与幂等，不包含真实支付能力。
