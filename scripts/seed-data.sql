USE citylink;

INSERT INTO venue_category (id, name, icon_url, sort_order, status) VALUES
  (1, 'Coffee', NULL, 10, 1),
  (2, 'Exhibition', NULL, 20, 1),
  (3, 'Fitness', NULL, 30, 1)
ON DUPLICATE KEY UPDATE name = VALUES(name);

INSERT INTO venue_space
(id, owner_user_id, category_id, name, city_code, address, longitude, latitude, avg_score, score_count, price_level, cover_url, status, version, created_at, updated_at)
VALUES
  (1001, NULL, 1, 'CityLink Coffee Lab', 'SHA', 'Shanghai Huangpu Experience Street 18', 121.475000, 31.231000, 4.80, 128, 2, 'https://images.unsplash.com/photo-1501339847302-ac426a4a7cbb', 1, 0, NOW(), NOW()),
  (1002, NULL, 2, 'Urban Light Gallery', 'SHA', 'Shanghai Xuhui Art Road 66', 121.446000, 31.204000, 4.70, 96, 3, 'https://images.unsplash.com/photo-1518998053901-5348d3961a04', 1, 0, NOW(), NOW()),
  (1003, NULL, 3, 'Metro Fit Studio', 'SHA', 'Shanghai JingAn Active Lane 9', 121.459000, 31.229000, 4.60, 77, 2, 'https://images.unsplash.com/photo-1534438327276-14e5300c3a48', 1, 0, NOW(), NOW())
ON DUPLICATE KEY UPDATE name = VALUES(name), updated_at = NOW();

INSERT INTO venue_detail
(venue_id, opening_hours, phone, description, tags, facilities, created_at, updated_at)
VALUES
  (1001, '09:00-22:00', '021-1001001', 'Specialty coffee tasting and quiet city corner for short stays.', JSON_ARRAY('coffee','quiet','near metro'), JSON_ARRAY('wifi','power','non-smoking'), NOW(), NOW()),
  (1002, '10:00-21:00', '021-1001002', 'Small curated exhibition space with weekend guided sessions.', JSON_ARRAY('exhibition','weekend','art'), JSON_ARRAY('cloakroom','guide','cafe'), NOW(), NOW()),
  (1003, '07:00-23:00', '021-1001003', 'Compact fitness studio for trial classes and day passes.', JSON_ARRAY('fitness','trial','coach'), JSON_ARRAY('locker','shower','parking'), NOW(), NOW())
ON DUPLICATE KEY UPDATE description = VALUES(description), updated_at = NOW();

INSERT INTO benefit_campaign
(id, venue_id, title, description, original_price, sale_price, stock_total, stock_available, user_limit, sale_start_at, sale_end_at, valid_start_at, valid_end_at, status, version, created_at, updated_at)
VALUES
  (2001, 1001, 'Coffee Tasting Trial', 'Limited CityLink coffee tasting pass.', 88.00, 29.90, 100, 100, 1, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 30 DAY), NOW(), DATE_ADD(NOW(), INTERVAL 60 DAY), 0, 0, NOW(), NOW())
ON DUPLICATE KEY UPDATE title = VALUES(title), updated_at = NOW();
