CREATE TABLE tickets (
    id           BIGSERIAL    PRIMARY KEY,
    title        VARCHAR(256) NOT NULL,
    description  TEXT,
    status       VARCHAR(32)  NOT NULL DEFAULT 'OPEN',
    priority     VARCHAR(16)  NOT NULL DEFAULT 'MEDIUM',
    category     VARCHAR(32)  NOT NULL DEFAULT 'TASK',
    creator_name VARCHAR(64)  NOT NULL,
    assignee_id  BIGINT,
    created_at   TIMESTAMP    NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMP    NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_tickets_assignee FOREIGN KEY (assignee_id) REFERENCES users (id)
);

CREATE INDEX idx_tickets_status     ON tickets (status);
CREATE INDEX idx_tickets_assignee   ON tickets (assignee_id);
CREATE INDEX idx_tickets_created_at ON tickets (created_at DESC);
