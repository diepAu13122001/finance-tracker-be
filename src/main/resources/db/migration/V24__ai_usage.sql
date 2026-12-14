-- ============================================================
-- V24: Đếm lượt dùng AI theo tháng (fair use cho gói trọn đời)
-- Plus 30 lượt/tháng, Premium 300 lượt/tháng/người.
-- ============================================================
CREATE TABLE IF NOT EXISTS ai_usage (
    user_id       UUID       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    period        VARCHAR(7) NOT NULL, -- 'YYYY-MM'
    request_count INT        NOT NULL DEFAULT 0,
    PRIMARY KEY (user_id, period)
);
