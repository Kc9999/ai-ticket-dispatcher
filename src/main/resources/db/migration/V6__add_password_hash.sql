-- ======================================================================
-- V6: 用户认证字段 — username + password_hash
-- ======================================================================

ALTER TABLE users ADD COLUMN IF NOT EXISTS username VARCHAR(64) UNIQUE;
ALTER TABLE users ADD COLUMN IF NOT EXISTS password_hash VARCHAR(256);

-- 为现有用户设置默认用户名
UPDATE users SET username = 'admin'  WHERE email = 'zhangsan@example.com';
UPDATE users SET username = 'lisi'   WHERE email = 'lisi@example.com';
UPDATE users SET username = 'wangwu' WHERE email = 'wangwu@example.com';

COMMENT ON COLUMN users.username      IS '登录用户名（唯一）';
COMMENT ON COLUMN users.password_hash IS 'BCrypt 加密后的密码哈希（null = 待初始化）';
