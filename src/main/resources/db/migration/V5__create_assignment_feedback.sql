-- ======================================================================
-- V5: 人工纠偏反馈表 — 存贮人工纠正分配的数据，用于后续 AI 优化
-- ======================================================================

CREATE TABLE assignment_feedback (
    id                BIGSERIAL    PRIMARY KEY,
    ticket_id         BIGINT       NOT NULL,
    original_assignee_id  BIGINT,
    new_assignee_id       BIGINT,
    reason            TEXT         NOT NULL,
    created_at        TIMESTAMP    NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_feedback_ticket         FOREIGN KEY (ticket_id)             REFERENCES tickets (id),
    CONSTRAINT fk_feedback_original_user  FOREIGN KEY (original_assignee_id)  REFERENCES users   (id),
    CONSTRAINT fk_feedback_new_user       FOREIGN KEY (new_assignee_id)       REFERENCES users   (id)
);

CREATE INDEX idx_feedback_ticket ON assignment_feedback (ticket_id);
CREATE INDEX idx_feedback_created ON assignment_feedback (created_at DESC);

COMMENT ON TABLE  assignment_feedback               IS '人工纠偏反馈 — 用于后续 Prompt 优化 / 模型微调';
COMMENT ON COLUMN assignment_feedback.original_assignee_id IS '原处理人（AI/系统分配的）';
COMMENT ON COLUMN assignment_feedback.new_assignee_id      IS '新处理人（人工纠正的）';
COMMENT ON COLUMN assignment_feedback.reason               IS '纠正原因';
