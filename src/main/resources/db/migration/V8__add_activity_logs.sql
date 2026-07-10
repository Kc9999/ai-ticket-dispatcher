-- ======================================================================
-- V8: 操作日志表
-- ======================================================================

CREATE TABLE activity_logs (
    id          BIGSERIAL    PRIMARY KEY,
    ticket_id   BIGINT       NOT NULL REFERENCES tickets(id) ON DELETE CASCADE,
    operator_id BIGINT       REFERENCES users(id),
    action      VARCHAR(32)  NOT NULL,
    detail      TEXT,
    created_at  TIMESTAMP    NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_activity_logs_ticket    ON activity_logs (ticket_id);
CREATE INDEX idx_activity_logs_operator  ON activity_logs (operator_id);
CREATE INDEX idx_activity_logs_created   ON activity_logs (created_at DESC);

COMMENT ON TABLE activity_logs IS '工单操作审计日志';
COMMENT ON COLUMN activity_logs.action IS '操作类型: CREATED / STATUS_CHANGE / REASSIGN / UPDATED / DELETED / NOTE';
