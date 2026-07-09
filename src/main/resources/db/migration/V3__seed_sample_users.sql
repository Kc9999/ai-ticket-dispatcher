INSERT INTO users (name, email, role) VALUES
    ('张三', 'zhangsan@example.com', 'ADMIN'),
    ('李四', 'lisi@example.com', 'AGENT'),
    ('王五', 'wangwu@example.com', 'AGENT')
ON CONFLICT (email) DO NOTHING;
