# CityLink 城市权益与体验平台：后端重构开发需求文档

> 用途：将本文件直接交给 Codex / AI 编程代理生成项目。目标是设计一个**不复用黑马点评原代码、不沿用原命名**，但完整覆盖其核心技术点，并进一步升级到稳定性、高并发、高性能、幂等、可观测、可扩展的后端项目。
同时需要持续的维护到https://github.com/zqz-bit/CityLink上(第一次时是空仓库)
---

## 0. 给 Codex 的硬性要求

1. 不得使用 `hm-dianping`、`dianping`、`shop`、`voucher`、`blog` 等明显贴近原项目的包名、模块名、接口路径或表名。
2. 项目包名建议：`com.citylink`。
3. 产品命名：`CityLink`，定位为“城市本地生活权益、体验票、内容种草与智能推荐平台”。
4. 使用 Java + Spring Boot 技术栈，主后端以“模块化单体”落地，保留清晰领域边界，后续可拆成微服务。
5. 核心异步通信优先使用 Kafka；Redis Stream 只作为教学覆盖点或本地补偿队列，不作为主业务消息总线。
6. 必须覆盖以下技术点：MySQL、MyBatis-Plus、Redis、Lua、Redisson、缓存穿透/击穿/雪崩治理、分布式锁、秒杀/高并发抢权益、一人一单、异步下单、签到 BitMap、UV HyperLogLog、附近商户 GEO、共同关注 Set、Feed 流 SortedSet、Kafka、幂等、限流、熔断降级、任务补偿、可观测性、Docker Compose、压测脚本或压测说明。
7. 不要求实现复杂正式支付；使用 mock 支付即可，但支付回调必须按真实场景做幂等。
8. 必须提供简易前端页面 `frontend/index.html` 用于接口测试。
9. 所有敏感配置从环境变量读取，不要写死 API Key、数据库密码、JWT 密钥。
10. 代码要有 README，说明本地启动、服务器部署、初始化 SQL、Kafka Topic、压测方法。

---

## 1. 产品场景

### 1.1 产品名称

CityLink：城市权益与体验平台。

### 1.2 产品定位

用户可以在平台中发现附近的城市体验场景，例如餐饮体验、健身体验、展览活动、亲子体验、自习空间、咖啡体验、运动场馆等。平台提供限时权益包、体验票、附近推荐、内容种草、关注关系、签到成长、AI 行程推荐与 AI 商家文案助手。

该产品表面上不是“点评项目”，而是“本地生活权益 + 内容社区 + AI 助手 + 高并发权益领取”的综合项目，但底层技术点完整覆盖原黑马点评知识路径。

### 1.3 角色

- 普通用户：登录、浏览附近场地、领取限时权益、下单、支付、发布内容、关注、签到、使用 AI 推荐。
- 内容创作者：发布城市体验内容，获得关注与曝光。
- 商家运营：管理场地、发布权益活动、查看活动数据、生成 AI 活动文案。
- 平台管理员：审核内容、管理分类、监控系统、查看运营指标。

### 1.4 核心业务闭环

1. 用户短信验证码登录。
2. 浏览附近场地与热门权益。
3. 参与高并发限时权益抢购。
4. 订单异步创建，mock 支付，权益核销。
5. 用户发布体验内容。
6. 关注创作者或商家，Feed 流推送内容。
7. 每日签到、统计连续签到。
8. 统计 UV、热榜、浏览行为。
9. AI 根据用户位置、偏好、预算、时间生成城市体验计划。
10. 商家使用 AI 生成权益标题、卖点与内容摘要。

---

## 2. 推荐技术栈

### 2.1 后端基础

- Java 21
- Spring Boot 3.5.x
- Maven
- Spring Web MVC
- Spring Validation
- Spring Security + JWT
- MyBatis-Plus
- MySQL 8.4 LTS
- Flyway 或 Liquibase，优先 Flyway
- Lombok，可选；如果使用 Java record，也可以少用 Lombok
- MapStruct，可选，用于 DTO 与 Entity 转换

### 2.2 缓存与高并发

- Redis 8.x 或兼容 Redis 协议的发行版
- Redisson
- Spring Data Redis
- Lua 脚本
- Caffeine 本地缓存，可选但建议实现热点场地详情二级缓存
- 布隆过滤器：可先用 Redisson BloomFilter 或自定义简单位图实现

### 2.3 异步与事件驱动

- Apache Kafka 4.x，开发环境单节点 KRaft 模式
- Spring Kafka
- Kafka Dead Letter Topic
- Kafka 消费者手动 ack
- 消息幂等表 `processed_message`
- 业务事件 Outbox 表 `outbox_event`，用于 DB 事务后可靠投递
- Redis Stream：仅用于覆盖原项目异步队列知识点，作为 flash claim 的本地 pending/compensation buffer 示例

### 2.4 搜索与推荐

- Elasticsearch 8.x/9.x 或 OpenSearch 2.x，MVP 可先用 MySQL LIKE + Redis 热榜，第二阶段接搜索引擎
- 用户行为事件通过 Kafka 进入行为流水表
- 简单推荐：基于地理位置、分类偏好、热度分数、最近浏览

### 2.5 AI 功能

- 使用 OpenAI-compatible API Client，支持通过环境变量配置：
  - `AI_BASE_URL`
  - `AI_API_KEY`
  - `AI_MODEL`
- 功能：
  - AI 城市体验计划生成
  - AI 商家活动文案生成
  - AI 内容摘要
  - AI 内容风控初筛
- AI 调用必须加超时、限流、降级、结果缓存和用量统计。

### 2.6 稳定性与治理

- Resilience4j 或 Sentinel，MVP 推荐 Sentinel 体现限流/熔断/系统保护；也可以同时引入 Resilience4j 对外部 AI API 做熔断、超时、重试。
- 接口限流：Redis + Lua Token Bucket 或 Bucket4j Redis。
- 幂等：请求幂等表 + Redis 幂等短缓存 + DB 唯一约束。
- 乐观锁：核心状态流转表使用 `version` 字段。
- 分布式锁：Redisson，用于缓存重建、活动发布、关键运营动作；秒杀主链路优先用 Redis Lua 原子扣减而不是粗粒度锁。
- 任务调度：Spring Scheduler + ShedLock 或 XXL-JOB，可先用 Spring Scheduler。

### 2.7 可观测性

- Spring Boot Actuator
- Micrometer
- Prometheus
- Grafana
- OpenTelemetry Java Agent，可选
- Loki + Promtail，可选
- 统一 traceId：日志 MDC + 响应头 `X-Trace-Id`

### 2.8 部署

- Docker
- Docker Compose
- Nginx 反向代理
- 京东云单机部署优先：一台服务器跑所有容器；生产说明中给出可扩展到多机的方式。

---

## 3. 黑马点评技术点映射，但换业务皮肤

| 原知识点 | CityLink 中的新业务表达 | 实现方式 |
|---|---|---|
| 短信登录 | OTP 登录 / 免密登录 | Redis 存验证码、登录限流、JWT |
| 商户缓存 | 城市场地详情缓存 | Caffeine + Redis + 逻辑过期 + 互斥重建 |
| 缓存穿透 | 不存在场地/活动查询 | 布隆过滤器 + 空值缓存 |
| 缓存击穿 | 热门场地详情 | 逻辑过期 + Redisson 锁 + 异步重建 |
| 缓存雪崩 | 大量 Key 同时过期 | TTL 随机扰动 + 分批预热 |
| 秒杀券 | 限时体验权益 claim | Redis Lua 原子扣库存 + Kafka 异步建单 |
| 一人一单 | 同一权益每人限领 | Redis Set + DB unique(user_id,campaign_id) |
| Redis Stream | 本地 pending buffer / 补偿队列 | 非主链路，只用于覆盖知识点 |
| 分布式锁 | 活动发布、防重复重建缓存 | Redisson RLock |
| 全局 ID | 订单号、事件 ID | Redis ID Worker 或 Snowflake |
| 签到 | 每日 presence | Redis BitMap |
| UV | 场地访问独立访客 | Redis HyperLogLog |
| 共同关注 | 共同关注创作者/商家 | Redis Set intersection |
| Feed 流 | 关注内容流 | Redis ZSet inbox + Kafka fanout |
| 附近商户 | 附近场地 | Redis GEO |
| 达人探店 | 城市体验内容 story | 内容表 + 互动表 + Feed |

---

## 4. 架构设计

### 4.1 推荐形态

MVP 阶段采用模块化单体：一个 Spring Boot 应用，内部按领域拆包，部署复杂度低，适合一台京东云服务器。

后续可拆为：

- identity-service
- venue-service
- campaign-service
- order-service
- content-service
- social-service
- ai-service
- notification-service
- admin-service

### 4.2 模块划分

```text
citylink-server
├─ bootstrap              # 启动、全局配置
├─ common                 # 统一响应、异常、工具、ID、Trace
├─ security               # JWT、认证拦截、权限
├─ identity               # 用户、OTP 登录、令牌
├─ venue                  # 场地、分类、附近、详情缓存
├─ campaign               # 权益活动、库存预热、限时抢
├─ order                  # 订单、支付、核销、状态机
├─ content                # 体验内容、评论、点赞
├─ social                 # 关注关系、Feed 流
├─ growth                 # 签到、积分、用户成长
├─ analytics              # UV、PV、热榜、行为事件
├─ search                 # 搜索索引、搜索接口
├─ ai                     # 大模型功能
├─ message                # Kafka producer/consumer、DLT、Outbox
├─ job                    # 定时补偿、缓存预热、订单超时
└─ admin                  # 管理端接口
```

### 4.3 核心链路

#### 4.3.1 场地详情查询

1. API 收到 `GET /api/venues/{id}`。
2. 本地 Caffeine 查询。
3. Redis 查询。
4. 若 Redis 命中且未逻辑过期，直接返回。
5. 若逻辑过期，先返回旧值，同时尝试 Redisson 锁异步重建。
6. 若 Redis 未命中，检查布隆过滤器。
7. 布隆过滤器判定不存在则直接返回 404。
8. 查 DB。
9. DB 不存在写入空值缓存，短 TTL。
10. DB 存在写 Redis，TTL 加随机扰动。

#### 4.3.2 限时权益领取

目标：高并发下不超卖、不重复领取、低延迟、可补偿。

流程：

1. 活动发布时预热库存到 Redis：`flash:stock:{campaignId}`。
2. 用户请求 `POST /api/flash/campaigns/{campaignId}/claim`，必须带 `Idempotency-Key` 请求头。
3. 限流组件先按用户、活动、IP 做限流。
4. Lua 脚本原子执行：
   - 校验活动窗口是否开放。
   - 校验库存大于 0。
   - 校验用户是否已领取。
   - 校验幂等 Key 是否已经处理。
   - 扣减 Redis 库存。
   - 将用户加入 `flash:buyers:{campaignId}`。
   - 写入短期幂等结果。
   - 写入 Redis pending buffer：`flash:pending:zset` 或 Redis Stream `flash:pending:stream`。
5. API 线程发送 Kafka 事件 `flash.claim.accepted`。
6. 如果 Kafka 发送成功，返回 `ACCEPTED` 和 `orderIntentId`。
7. 如果 Kafka 发送失败，不立即回滚，依靠 pending buffer relay job 重试发送；超过最大重试则执行补偿 Lua：恢复库存、移除买家标记、幂等状态置为失败。
8. Kafka 消费者创建订单：
   - DB 唯一索引 `uniq_user_campaign` 防止重复。
   - 消息幂等表 `processed_message` 防重复消费。
   - 订单创建成功后发送 `order.created`。
9. 用户轮询 `GET /api/orders/by-intent/{intentId}` 查询最终订单。

#### 4.3.3 支付与超时取消

1. 订单创建后状态为 `PENDING_PAYMENT`，设置 `expire_at`。
2. mock 支付接口 `POST /api/orders/{orderNo}/pay/mock`。
3. 支付回调必须使用 `payment_no` 或 `callback_id` 幂等。
4. DB 状态机更新：只允许 `PENDING_PAYMENT -> PAID`。
5. 定时任务扫描过期订单，发送 Kafka `order.expire.requested`。
6. 消费者执行取消：只允许 `PENDING_PAYMENT -> CLOSED`，并补偿 DB 库存或统计库存。
7. 秒杀活动 Redis 库存是否回补由业务策略决定：MVP 可以回补，生产可按活动类型配置。

#### 4.3.4 Feed 流

1. 创作者/商家发布 story。
2. 写 DB。
3. 发送 Kafka `content.story.published`。
4. Feed Fanout Consumer 拉取粉丝列表。
5. 普通账号：推模式，写入粉丝 `feed:inbox:{userId}` ZSet。
6. 大 V/高粉账号：拉模式，用户读取时合并大 V timeline。
7. Feed 查询：读取 ZSet，按 score 倒序分页，缺失内容回源 DB。

#### 4.3.5 AI 任务

1. 同步轻量接口：活动文案生成、内容摘要，设置 5-10 秒超时。
2. 重任务：AI 行程规划，先创建 `ai_task`，发送 Kafka `ai.task.requested`，异步处理。
3. 每个用户每日 AI 调用额度记录在 Redis：`ai:quota:{userId}:{yyyyMMdd}`。
4. AI 结果缓存：同样输入 hash 作为 key，降低费用。
5. AI API 失败降级：返回模板化推荐或历史热榜。

---

## 5. 数据库设计

数据库名：`citylink`。

### 5.1 用户与认证

```sql
CREATE TABLE member_account (
  id BIGINT PRIMARY KEY,
  phone_hash VARCHAR(128) NOT NULL UNIQUE,
  nickname VARCHAR(64) NOT NULL,
  avatar_url VARCHAR(512),
  city_code VARCHAR(32),
  status TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL,
  updated_at DATETIME NOT NULL
);

CREATE TABLE member_profile (
  user_id BIGINT PRIMARY KEY,
  gender TINYINT,
  birthday DATE,
  interest_tags JSON,
  bio VARCHAR(512),
  created_at DATETIME NOT NULL,
  updated_at DATETIME NOT NULL
);
```

### 5.2 场地

```sql
CREATE TABLE venue_category (
  id BIGINT PRIMARY KEY,
  name VARCHAR(64) NOT NULL,
  icon_url VARCHAR(512),
  sort_order INT NOT NULL DEFAULT 0,
  status TINYINT NOT NULL DEFAULT 1
);

CREATE TABLE venue_space (
  id BIGINT PRIMARY KEY,
  owner_user_id BIGINT,
  category_id BIGINT NOT NULL,
  name VARCHAR(128) NOT NULL,
  city_code VARCHAR(32) NOT NULL,
  address VARCHAR(256) NOT NULL,
  longitude DECIMAL(10,6) NOT NULL,
  latitude DECIMAL(10,6) NOT NULL,
  avg_score DECIMAL(3,2) NOT NULL DEFAULT 0,
  score_count INT NOT NULL DEFAULT 0,
  price_level TINYINT NOT NULL DEFAULT 1,
  cover_url VARCHAR(512),
  status TINYINT NOT NULL DEFAULT 1,
  version INT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL,
  updated_at DATETIME NOT NULL,
  KEY idx_city_category (city_code, category_id),
  KEY idx_lng_lat (longitude, latitude)
);

CREATE TABLE venue_detail (
  venue_id BIGINT PRIMARY KEY,
  opening_hours VARCHAR(256),
  phone VARCHAR(64),
  description TEXT,
  tags JSON,
  facilities JSON,
  created_at DATETIME NOT NULL,
  updated_at DATETIME NOT NULL
);
```

### 5.3 权益活动与订单

```sql
CREATE TABLE benefit_campaign (
  id BIGINT PRIMARY KEY,
  venue_id BIGINT NOT NULL,
  title VARCHAR(128) NOT NULL,
  description TEXT,
  original_price DECIMAL(10,2) NOT NULL,
  sale_price DECIMAL(10,2) NOT NULL,
  stock_total INT NOT NULL,
  stock_available INT NOT NULL,
  user_limit INT NOT NULL DEFAULT 1,
  sale_start_at DATETIME NOT NULL,
  sale_end_at DATETIME NOT NULL,
  valid_start_at DATETIME NOT NULL,
  valid_end_at DATETIME NOT NULL,
  status TINYINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL,
  updated_at DATETIME NOT NULL,
  KEY idx_venue_status (venue_id, status),
  KEY idx_sale_window (sale_start_at, sale_end_at)
);

CREATE TABLE benefit_order (
  id BIGINT PRIMARY KEY,
  order_no VARCHAR(64) NOT NULL UNIQUE,
  order_intent_id VARCHAR(64) NOT NULL UNIQUE,
  user_id BIGINT NOT NULL,
  campaign_id BIGINT NOT NULL,
  venue_id BIGINT NOT NULL,
  amount DECIMAL(10,2) NOT NULL,
  status VARCHAR(32) NOT NULL,
  idempotency_key VARCHAR(128) NOT NULL,
  expire_at DATETIME,
  paid_at DATETIME,
  used_at DATETIME,
  closed_at DATETIME,
  version INT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL,
  updated_at DATETIME NOT NULL,
  UNIQUE KEY uniq_user_campaign (user_id, campaign_id),
  KEY idx_user_status (user_id, status),
  KEY idx_expire_status (status, expire_at)
);

CREATE TABLE payment_record (
  id BIGINT PRIMARY KEY,
  payment_no VARCHAR(64) NOT NULL UNIQUE,
  order_no VARCHAR(64) NOT NULL,
  user_id BIGINT NOT NULL,
  amount DECIMAL(10,2) NOT NULL,
  status VARCHAR(32) NOT NULL,
  provider VARCHAR(32) NOT NULL DEFAULT 'mock',
  callback_id VARCHAR(128),
  paid_at DATETIME,
  created_at DATETIME NOT NULL,
  updated_at DATETIME NOT NULL,
  UNIQUE KEY uniq_callback (provider, callback_id)
);
```

### 5.4 内容与社交

```sql
CREATE TABLE experience_story (
  id BIGINT PRIMARY KEY,
  author_id BIGINT NOT NULL,
  venue_id BIGINT,
  title VARCHAR(128) NOT NULL,
  content TEXT NOT NULL,
  images JSON,
  status VARCHAR(32) NOT NULL DEFAULT 'PUBLISHED',
  like_count INT NOT NULL DEFAULT 0,
  comment_count INT NOT NULL DEFAULT 0,
  view_count INT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL,
  updated_at DATETIME NOT NULL,
  KEY idx_author_time (author_id, created_at),
  KEY idx_venue_time (venue_id, created_at)
);

CREATE TABLE story_comment (
  id BIGINT PRIMARY KEY,
  story_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  parent_id BIGINT,
  content VARCHAR(1000) NOT NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'VISIBLE',
  created_at DATETIME NOT NULL,
  KEY idx_story_time (story_id, created_at)
);

CREATE TABLE story_like_record (
  id BIGINT PRIMARY KEY,
  story_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  created_at DATETIME NOT NULL,
  UNIQUE KEY uniq_story_user (story_id, user_id)
);

CREATE TABLE follow_connection (
  id BIGINT PRIMARY KEY,
  follower_id BIGINT NOT NULL,
  target_id BIGINT NOT NULL,
  target_type VARCHAR(32) NOT NULL,
  created_at DATETIME NOT NULL,
  UNIQUE KEY uniq_follow (follower_id, target_id, target_type),
  KEY idx_target (target_id, target_type)
);
```

### 5.5 幂等、消息、AI

```sql
CREATE TABLE idempotent_request (
  id BIGINT PRIMARY KEY,
  idem_key VARCHAR(128) NOT NULL,
  user_id BIGINT NOT NULL,
  method VARCHAR(16) NOT NULL,
  path VARCHAR(256) NOT NULL,
  request_hash VARCHAR(128) NOT NULL,
  status VARCHAR(32) NOT NULL,
  response_body JSON,
  expire_at DATETIME NOT NULL,
  created_at DATETIME NOT NULL,
  updated_at DATETIME NOT NULL,
  UNIQUE KEY uniq_idem (user_id, method, path, idem_key)
);

CREATE TABLE processed_message (
  id BIGINT PRIMARY KEY,
  event_id VARCHAR(64) NOT NULL UNIQUE,
  topic_name VARCHAR(128) NOT NULL,
  message_key VARCHAR(128),
  consumer_group VARCHAR(128) NOT NULL,
  processed_at DATETIME NOT NULL,
  KEY idx_topic_group (topic_name, consumer_group)
);

CREATE TABLE outbox_event (
  id BIGINT PRIMARY KEY,
  event_id VARCHAR(64) NOT NULL UNIQUE,
  aggregate_type VARCHAR(64) NOT NULL,
  aggregate_id VARCHAR(64) NOT NULL,
  topic_name VARCHAR(128) NOT NULL,
  message_key VARCHAR(128) NOT NULL,
  payload JSON NOT NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'NEW',
  retry_count INT NOT NULL DEFAULT 0,
  next_retry_at DATETIME,
  created_at DATETIME NOT NULL,
  updated_at DATETIME NOT NULL,
  KEY idx_status_retry (status, next_retry_at)
);

CREATE TABLE ai_task (
  id BIGINT PRIMARY KEY,
  task_no VARCHAR(64) NOT NULL UNIQUE,
  user_id BIGINT NOT NULL,
  task_type VARCHAR(64) NOT NULL,
  input_hash VARCHAR(128) NOT NULL,
  input_json JSON NOT NULL,
  result_json JSON,
  status VARCHAR(32) NOT NULL,
  error_message VARCHAR(512),
  created_at DATETIME NOT NULL,
  updated_at DATETIME NOT NULL,
  KEY idx_user_time (user_id, created_at)
);

CREATE TABLE ai_usage_record (
  id BIGINT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  task_type VARCHAR(64) NOT NULL,
  prompt_tokens INT DEFAULT 0,
  completion_tokens INT DEFAULT 0,
  cost_amount DECIMAL(10,4) DEFAULT 0,
  created_at DATETIME NOT NULL,
  KEY idx_user_day (user_id, created_at)
);
```

---

## 6. Redis Key 设计

| Key | 类型 | TTL | 用途 |
|---|---|---:|---|
| `otp:login:{phoneHash}` | String | 5m | 登录验证码 |
| `rate:otp:{phoneHash}` | String/Counter | 1m | 验证码发送限流 |
| `session:refresh:{jti}` | String | 7d | Refresh Token 黑白名单 |
| `cache:venue:{venueId}` | String JSON | 30m + jitter | 场地详情缓存 |
| `cache:null:venue:{venueId}` | String | 2m | 空值缓存防穿透 |
| `lock:venue:rebuild:{venueId}` | RLock | 30s | 热点缓存重建锁 |
| `bf:venue:id` | BloomFilter | 常驻 | 场地 ID 布隆过滤 |
| `geo:venue:{cityCode}:{categoryId}` | GEO | 常驻 | 附近场地 |
| `flash:stock:{campaignId}` | String Number | 活动结束 | 秒杀库存 |
| `flash:buyers:{campaignId}` | Set | 活动结束+7d | 已领取用户 |
| `flash:idem:{campaignId}:{userId}:{idemKey}` | String JSON | 24h | 秒杀幂等结果 |
| `flash:pending:zset` | ZSet | 常驻 | Kafka 发送补偿队列 |
| `sign:{userId}:{yyyyMM}` | Bitmap | 400d | 月签到 |
| `uv:venue:{venueId}:{yyyyMMdd}` | HyperLogLog | 30d | 场地 UV |
| `follow:user:{userId}` | Set | 常驻 | 用户关注集合 |
| `fans:target:{targetType}:{targetId}` | Set | 常驻 | 粉丝集合 |
| `feed:inbox:{userId}` | ZSet | 30d | 关注 Feed 收件箱 |
| `rank:venue:hot:{cityCode}:{yyyyMMdd}` | ZSet | 7d | 城市场地热榜 |
| `ai:quota:{userId}:{yyyyMMdd}` | Counter | 2d | AI 每日额度 |
| `ai:cache:{taskType}:{inputHash}` | String JSON | 1d-7d | AI 结果缓存 |

---

## 7. Kafka Topic 设计

### 7.1 Topic 清单

| Topic | Key | 生产者 | 消费者 | 说明 |
|---|---|---|---|---|
| `flash.claim.accepted` | `campaignId:userId` | campaign | order | 抢权益成功，异步建单 |
| `order.created` | `orderNo` | order | notification/analytics | 订单创建事件 |
| `order.paid` | `orderNo` | order | campaign/notification/analytics | 支付成功 |
| `order.expire.requested` | `orderNo` | job | order | 订单超时关闭 |
| `content.story.published` | `authorId` | content | social/search/ai/analytics | 内容发布 |
| `social.feed.fanout` | `storyId` | social | social | Feed 推送任务 |
| `search.index.venue` | `venueId` | venue/admin | search | 场地索引更新 |
| `search.index.story` | `storyId` | content | search | 内容索引更新 |
| `ai.task.requested` | `taskNo` | ai | ai-worker | AI 异步任务 |
| `ai.task.completed` | `taskNo` | ai-worker | notification/analytics | AI 完成 |
| `user.behavior.logged` | `userId` | all modules | analytics/recommend | 用户行为流 |
| `notification.send` | `userId` | order/social/ai | notification | 通知发送 |
| `*.dlt` | 原 key | Kafka error handler | manual/admin | 死信主题 |

### 7.2 Event Envelope

所有 Kafka 消息统一包一层 envelope：

```json
{
  "eventId": "EVT_20260604_000001",
  "eventType": "flash.claim.accepted",
  "schemaVersion": 1,
  "occurredAt": "2026-06-04T12:00:00Z",
  "traceId": "...",
  "producer": "citylink-campaign",
  "payload": {}
}
```

### 7.3 Kafka 消费规范

1. 消费者使用手动 ack。
2. 业务 DB 事务提交后再 ack。
3. 先查 `processed_message`，如果 eventId 已处理，直接 ack。
4. 消费成功后插入 `processed_message`。
5. 异常使用 retry topic 或 Spring Kafka error handler，超过次数投递 DLT。
6. 所有消费者逻辑必须幂等。

---

## 8. 接口设计

### 8.1 统一响应

```json
{
  "code": "OK",
  "message": "success",
  "data": {},
  "traceId": "...",
  "timestamp": 1780555200000
}
```

错误码示例：

- `AUTH_REQUIRED`
- `AUTH_INVALID_OTP`
- `RATE_LIMITED`
- `IDEMPOTENCY_CONFLICT`
- `CAMPAIGN_NOT_STARTED`
- `CAMPAIGN_ENDED`
- `CAMPAIGN_SOLD_OUT`
- `CAMPAIGN_ALREADY_CLAIMED`
- `ORDER_STATE_INVALID`
- `AI_QUOTA_EXCEEDED`
- `SYSTEM_BUSY`

### 8.2 认证

#### 发送验证码

`POST /api/auth/otp/send`

```json
{
  "phone": "13800000000"
}
```

#### OTP 登录

`POST /api/auth/otp/login`

```json
{
  "phone": "13800000000",
  "code": "123456"
}
```

返回：

```json
{
  "accessToken": "jwt",
  "refreshToken": "jwt",
  "user": {
    "id": 1,
    "nickname": "CityUser001"
  }
}
```

### 8.3 场地

- `GET /api/venues/{id}`：场地详情，走缓存治理。
- `GET /api/venues/nearby?cityCode=SHA&categoryId=1&lng=121.47&lat=31.23&radius=3000&page=1&pageSize=10`：附近场地，走 Redis GEO。
- `GET /api/venues/search?keyword=咖啡&cityCode=SHA&page=1&pageSize=10`：搜索。
- `POST /api/admin/venues`：创建场地。
- `POST /api/admin/venues/{id}/refresh-cache`：手动刷新缓存。

### 8.4 权益活动

- `GET /api/campaigns/active?cityCode=SHA`：活动列表。
- `GET /api/campaigns/{id}`：活动详情。
- `POST /api/admin/campaigns`：创建活动。
- `POST /api/admin/campaigns/{id}/publish`：发布并预热库存。
- `POST /api/flash/campaigns/{id}/claim`：抢权益，必须带 `Idempotency-Key`。

抢权益响应：

```json
{
  "orderIntentId": "INTENT_...",
  "status": "ACCEPTED",
  "message": "请求已受理，请稍后查询订单"
}
```

### 8.5 订单与支付

- `GET /api/orders/by-intent/{intentId}`：查询异步建单结果。
- `GET /api/orders/{orderNo}`：订单详情。
- `POST /api/orders/{orderNo}/pay/mock`：mock 支付。
- `POST /api/orders/{orderNo}/use`：核销权益。
- `POST /api/payment/mock/callback`：mock 支付回调，必须幂等。

### 8.6 内容与社交

- `POST /api/stories`：发布体验内容。
- `GET /api/stories/{id}`：内容详情。
- `POST /api/stories/{id}/like`：点赞/取消点赞。
- `POST /api/stories/{id}/comments`：评论。
- `POST /api/social/follow`：关注用户/商家。
- `DELETE /api/social/follow`：取消关注。
- `GET /api/social/common-follows?targetUserId=2`：共同关注。
- `GET /api/feed?lastScore=&pageSize=10`：Feed 滚动分页。

### 8.7 成长与统计

- `POST /api/growth/checkin`：每日签到。
- `GET /api/growth/checkin/month?yyyyMM=202606`：月签到位图结果。
- `GET /api/analytics/venues/{id}/uv?date=2026-06-04`：UV。
- `GET /api/analytics/hot-venues?cityCode=SHA`：热榜。

### 8.8 AI

#### AI 行程推荐

`POST /api/ai/trip-plan`

```json
{
  "cityCode": "SHA",
  "lng": 121.47,
  "lat": 31.23,
  "budget": 200,
  "durationHours": 4,
  "preferences": ["咖啡", "展览", "安静"]
}
```

响应可以同步返回，也可以返回 taskNo：

```json
{
  "taskNo": "AI_...",
  "status": "PROCESSING"
}
```

#### AI 商家活动文案

`POST /api/ai/merchant/campaign-copy`

```json
{
  "venueId": 1,
  "campaignType": "LIMITED_EXPERIENCE",
  "sellingPoints": ["周末可用", "双人套餐", "近地铁"]
}
```

#### AI 内容摘要

`POST /api/ai/stories/{storyId}/summary`

---

## 9. 幂等设计

### 9.1 HTTP 幂等

需要幂等的接口：

- 抢权益
- 支付
- 支付回调
- 核销
- 发布内容，建议支持
- 关注，天然通过唯一索引幂等

规则：

1. 客户端请求头传 `Idempotency-Key`。
2. 后端计算 `request_hash`。
3. 同一用户、同一路径、同一幂等 Key 下：
   - request_hash 相同：返回第一次结果。
   - request_hash 不同：返回 `IDEMPOTENCY_CONFLICT`。
4. Redis 存短期结果，DB 存最终记录。

### 9.2 消息幂等

1. 每条事件都有 `eventId`。
2. 消费前检查 `processed_message`。
3. 核心业务还有 DB 唯一约束二次兜底。
4. 消费后记录 eventId。

### 9.3 状态机幂等

订单状态只能按合法路径流转：

```text
PENDING_PAYMENT -> PAID -> AVAILABLE -> USED
PENDING_PAYMENT -> CLOSED
PAID -> REFUNDING -> REFUNDED
```

使用 SQL 条件更新：

```sql
UPDATE benefit_order
SET status = 'PAID', version = version + 1, paid_at = NOW()
WHERE order_no = ? AND status = 'PENDING_PAYMENT' AND version = ?;
```

---

## 10. 高并发与稳定性要求

### 10.1 MVP 性能目标

在单台京东云服务器资源有限的情况下，目标按“可演示、可压测”设置：

- 场地详情缓存命中接口：P95 < 50ms。
- 限时权益领取入口：单机 1000 QPS 可演示，失败时返回明确错误码。
- Kafka 异步建单延迟：P95 < 1s。
- 不允许超卖。
- 同一用户同一活动不允许多单。
- 任何重复消息不允许产生重复订单。

### 10.2 生产化目标说明

生产部署可扩展为：

- 应用多实例。
- Redis 主从/哨兵或云 Redis。
- Kafka 3 broker 以上，replication factor = 3。
- MySQL 主从读写分离或云 RDS。
- Prometheus + Grafana 独立监控。
- Nginx/LB 多实例。

### 10.3 限流策略

- OTP：手机号 1 分钟 1 次，1 天 10 次。
- 抢权益：用户级 1 秒 1 次；活动级全局 QPS 根据活动容量配置。
- AI：普通用户每日 10 次，商家每日 50 次。
- 内容发布：用户每分钟 3 篇。

### 10.4 降级策略

- Redis 异常：核心秒杀直接返回 `SYSTEM_BUSY`，不降级到 DB 扣库存。
- Kafka 异常：写入 pending buffer，后台补偿。
- AI API 异常：返回规则模板或热榜推荐。
- 搜索引擎异常：降级到 MySQL 简单搜索。
- Feed 写入失败：通过 Kafka DLT 重放。

---

## 11. 定时任务与补偿任务

| 任务 | 周期 | 说明 |
|---|---:|---|
| `FlashPendingRelayJob` | 1s-5s | 扫描 Redis pending buffer，重发 Kafka |
| `OrderTimeoutJob` | 30s | 扫描过期未支付订单，发送过期事件 |
| `OutboxRelayJob` | 1s-5s | 发送 DB outbox 事件到 Kafka |
| `VenueCacheWarmupJob` | 5m | 预热热门场地缓存 |
| `HotRankFlushJob` | 1m | Redis 热榜聚合落库，可选 |
| `AiTaskTimeoutJob` | 1m | 超时 AI 任务置失败 |
| `DltReplayJob` | 手动触发 | 管理端重放死信消息 |

---

## 12. 安全设计

1. 手机号不明文存储，数据库存 phone_hash；MVP 如需调试可保留 mock phone，但要标注非生产。
2. JWT Secret 从环境变量读取。
3. AI API Key 从环境变量读取，日志中必须脱敏。
4. 所有写接口要求认证。
5. 管理端接口要求 `ADMIN` 角色。
6. 请求日志不要打印验证码、Token、API Key。
7. 用户输入做 Validation 与 XSS 过滤。
8. 内容发布进入 AI 风控或敏感词初筛。

---

## 13. Docker Compose 服务

MVP 需要以下容器：

- `mysql`
- `redis`
- `kafka`
- `kafka-ui`，可选
- `prometheus`
- `grafana`
- `citylink-server`
- `nginx`，服务器部署时启用

---

## 14. 推荐目录结构

```text
citylink/
├─ backend/
│  ├─ pom.xml
│  ├─ src/main/java/com/citylink/...
│  ├─ src/main/resources/
│  │  ├─ application.yml
│  │  ├─ application-local.yml
│  │  ├─ db/migration/V1__init_schema.sql
│  │  ├─ lua/flash_claim.lua
│  │  └─ mapper/*.xml
│  └─ src/test/java/com/citylink/...
├─ frontend/
│  └─ index.html
├─ deploy/
│  ├─ docker-compose.yml
│  ├─ nginx.conf
│  ├─ prometheus.yml
│  └─ grafana/
├─ scripts/
│  ├─ init-topics.sh
│  ├─ seed-data.sql
│  └─ k6-flash-claim.js
└─ README.md
```

---

## 15. 核心 Lua 脚本要求

文件：`backend/src/main/resources/lua/flash_claim.lua`

入参建议：

- KEYS[1] = `flash:stock:{campaignId}`
- KEYS[2] = `flash:buyers:{campaignId}`
- KEYS[3] = `flash:idem:{campaignId}:{userId}:{idemKey}`
- KEYS[4] = `flash:pending:zset`
- ARGV[1] = userId
- ARGV[2] = campaignId
- ARGV[3] = idemKey
- ARGV[4] = orderIntentId
- ARGV[5] = nowMillis
- ARGV[6] = pendingPayloadJson
- ARGV[7] = idemTtlSeconds

返回码：

- 0：成功
- 1：重复请求，返回已有结果
- 2：库存不足
- 3：已领取
- 4：活动状态非法

伪逻辑：

```lua
local idem = redis.call('GET', KEYS[3])
if idem then
  return {1, idem}
end

local stock = tonumber(redis.call('GET', KEYS[1]) or '-1')
if stock <= 0 then
  return {2, 'SOLD_OUT'}
end

if redis.call('SISMEMBER', KEYS[2], ARGV[1]) == 1 then
  return {3, 'ALREADY_CLAIMED'}
end

redis.call('DECR', KEYS[1])
redis.call('SADD', KEYS[2], ARGV[1])
redis.call('SETEX', KEYS[3], tonumber(ARGV[7]), ARGV[4])
redis.call('ZADD', KEYS[4], tonumber(ARGV[5]), ARGV[6])
return {0, ARGV[4]}
```

---

## 16. Codex 实现优先级

### Phase 1：基础可跑

1. 搭建 Spring Boot 项目、Docker Compose、MySQL、Redis、Kafka。
2. Flyway 初始化表。
3. 统一响应、异常、JWT、TraceId。
4. OTP 登录，验证码直接返回到响应中，便于开发测试；生产需替换短信服务。
5. 场地 CRUD、详情缓存、附近 GEO。
6. 活动创建、发布、库存预热。
7. 秒杀领取 Lua + Kafka 异步建单。
8. 订单查询、mock 支付、幂等支付。
9. 简易前端页面能完整跑通登录、查看场地、抢权益、查订单、支付。

### Phase 2：社区与增长

1. 内容发布、点赞、评论。
2. 关注关系。
3. Feed 流。
4. 签到 BitMap。
5. UV HyperLogLog。
6. 热榜 SortedSet。

### Phase 3：稳定性与可观测

1. Kafka DLT。
2. Outbox。
3. DLT 管理端重放。
4. Sentinel 或 Resilience4j。
5. Prometheus + Grafana。
6. 压测脚本。

### Phase 4：AI

1. AI Client 抽象。
2. AI 商家文案生成。
3. AI 内容摘要。
4. AI 行程推荐异步任务。
5. AI 限流、缓存、用量统计。

---

## 17. 验收标准

1. `docker compose up -d` 后，MySQL、Redis、Kafka、后端可启动。
2. 前端 `frontend/index.html` 可通过浏览器打开并测试接口。
3. 能登录并拿到 JWT。
4. 能查看附近场地。
5. 能创建和发布活动，并预热 Redis 库存。
6. 多次并发抢同一活动，不超卖。
7. 同一用户重复抢，不重复下单。
8. Kafka 消费重复消息，不重复建单。
9. 支付接口重复调用，不重复支付。
10. 签到 BitMap、UV HyperLogLog、附近 GEO、Feed ZSet、共同关注 Set 都有可调用接口。
11. AI Key 未配置时，AI 接口返回明确降级结果；AI Key 配置后可调用大模型。
12. Prometheus 可以采集应用 `/actuator/prometheus`。
13. README 包含启动、部署、压测、Topic 初始化说明。

---

## 18. 推荐 README 启动步骤

```bash
cd deploy
cp .env.example .env
# 修改 MySQL、Redis、JWT、AI 等配置
docker compose up -d

# 查看日志
docker logs -f citylink-server

# 初始化 Kafka Topic
bash scripts/init-topics.sh

# 打开前端
open frontend/index.html
```

服务器部署：

1. 京东云安全组开放 80、443、后端测试端口、SSH。
2. 不要对公网开放 MySQL、Redis、Kafka。
3. Nginx 只代理后端 API 与前端静态文件。
4. 使用 `.env` 管理配置。
5. AI API Key 只放服务器环境变量或 `.env`，不要提交 Git。

---

## 19. 简易压测建议

k6 抢权益脚本要覆盖：

1. 不同用户抢同一活动。
2. 同一用户重复请求同一幂等 Key。
3. 同一用户不同幂等 Key 重复抢同一活动。
4. 库存 100，请求 1000，最终订单数必须小于等于 100。
5. `benefit_order` 表中 `(user_id, campaign_id)` 不得重复。

---

## 20. 开发注意事项

1. 秒杀接口不要在请求线程直接写订单 DB。
2. 秒杀入口必须先 Redis Lua，再 Kafka。
3. Kafka 消费者必须幂等。
4. 业务状态更新必须用状态机条件更新。
5. 缓存重建必须防止并发击穿。
6. 热点 Key 加随机 TTL。
7. 所有对外接口返回 traceId。
8. 所有任务失败都要可重试、可观测。
9. 不要把 AI 调用放进核心下单链路。
10. 代码不要复刻原项目类名和接口。
