-- ======================================================================
-- V4: 处理人能力字段 + 分配日志表
-- ======================================================================

-- 4.1 users 表新增 current_load (当前负载) 和 rating (好评率)
ALTER TABLE users
    ADD COLUMN IF NOT EXISTS current_load INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS rating      NUMERIC(3,2) NOT NULL DEFAULT 5.0;

COMMENT ON COLUMN users.current_load IS '当前待处理工单数';
COMMENT ON COLUMN users.rating       IS '好评率 (0.00 ~ 5.00)';

-- 4.2 更新种子用户的负载和评分
UPDATE users SET current_load = 1, rating = 4.8 WHERE email = 'zhangsan@example.com';
UPDATE users SET current_load = 2, rating = 5.0 WHERE email = 'lisi@example.com';
UPDATE users SET current_load = 3, rating = 4.2 WHERE email = 'wangwu@example.com';

-- 4.3 分配日志表
CREATE TABLE assignment_logs (
    id           BIGSERIAL    PRIMARY KEY,
    ticket_id    BIGINT       NOT NULL,
    assignee_id  BIGINT,
    strategy     VARCHAR(32)  NOT NULL DEFAULT 'AI_MATCH',
    reason       TEXT,
    created_at   TIMESTAMP    NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_assignment_logs_ticket  FOREIGN KEY (ticket_id)  REFERENCES tickets (id),
    CONSTRAINT fk_assignment_logs_user    FOREIGN KEY (assignee_id) REFERENCES users   (id)
);

CREATE INDEX idx_assignment_logs_ticket    ON assignment_logs (ticket_id);
CREATE INDEX idx_assignment_logs_assignee  ON assignment_logs (assignee_id);
CREATE INDEX idx_assignment_logs_created   ON assignment_logs (created_at DESC);

COMMENT ON TABLE assignment_logs IS '工单分配记录';
COMMENT ON COLUMN assignment_logs.strategy IS '分配策略: AI_MATCH / LOAD_BALANCE / FALLBACK';
