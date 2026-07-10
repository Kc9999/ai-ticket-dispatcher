-- ======================================================================
-- V7: 技能标签系统
-- ======================================================================

CREATE TABLE skills (
    id          BIGSERIAL    PRIMARY KEY,
    name        VARCHAR(64)  NOT NULL UNIQUE,
    category    VARCHAR(32)  NOT NULL,
    description TEXT,
    created_at  TIMESTAMP    NOT NULL DEFAULT NOW()
);

CREATE TABLE agent_skills (
    id          BIGSERIAL    PRIMARY KEY,
    user_id     BIGINT       NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    skill_id    BIGINT       NOT NULL REFERENCES skills(id) ON DELETE CASCADE,
    proficiency INTEGER      NOT NULL DEFAULT 1,
    created_at  TIMESTAMP    NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_agent_skill UNIQUE (user_id, skill_id)
);

CREATE INDEX idx_agent_skills_user  ON agent_skills (user_id);
CREATE INDEX idx_agent_skills_skill ON agent_skills (skill_id);

INSERT INTO skills (name, category, description) VALUES
    ('Java', 'TECH', 'Java 后端开发'),
    ('Python', 'TECH', 'Python 脚本与后端'),
    ('前端', 'TECH', 'React / Vue / CSS'),
    ('数据库', 'TECH', 'SQL 调优与数据迁移'),
    ('运维', 'TECH', 'Docker / K8s / CI-CD'),
    ('支付', 'DOMAIN', '支付与结算业务'),
    ('用户系统', 'DOMAIN', '登录注册权限'),
    ('订单', 'DOMAIN', '订单与物流业务'),
    ('英文', 'LANGUAGE', '英文文档与沟通')
ON CONFLICT (name) DO NOTHING;
