CREATE TABLE member_account (
  id BIGINT PRIMARY KEY,
  phone_hash VARCHAR(128) NOT NULL UNIQUE,
  nickname VARCHAR(64) NOT NULL,
  avatar_url VARCHAR(512),
  city_code VARCHAR(32),
  role_code VARCHAR(32) NOT NULL DEFAULT 'USER',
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
