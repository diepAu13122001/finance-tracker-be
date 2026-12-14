-- ============================================================
-- V22: Theo dõi giá trước khi mua (Premium)
-- Ảnh chụp màn hình KHÔNG được lưu: AI đọc 1 lần → lưu thành dữ liệu.
-- ============================================================
CREATE TABLE IF NOT EXISTS price_watches (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    name            VARCHAR(200) NOT NULL,
    normalized_name VARCHAR(200) NOT NULL,
    unit            VARCHAR(30),
    target_price    BIGINT CHECK (target_price IS NULL OR target_price > 0),
    notes           TEXT,
    created_at      TIMESTAMP    NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP    NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_price_watches_user ON price_watches (user_id, normalized_name);

CREATE TABLE IF NOT EXISTS price_records (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    watch_id    UUID        NOT NULL REFERENCES price_watches (id) ON DELETE CASCADE,
    user_id     UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    price       BIGINT      NOT NULL CHECK (price > 0),
    store       VARCHAR(120),
    url         VARCHAR(500),
    observed_at DATE        NOT NULL,
    source      VARCHAR(12) NOT NULL DEFAULT 'MANUAL' CHECK (source IN ('MANUAL', 'SCREENSHOT')),
    note        VARCHAR(300),
    created_at  TIMESTAMP   NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_price_records_watch ON price_records (watch_id, observed_at DESC);

DROP TRIGGER IF EXISTS trigger_price_watches_updated_at ON price_watches;
CREATE TRIGGER trigger_price_watches_updated_at BEFORE UPDATE ON price_watches
    FOR EACH ROW EXECUTE FUNCTION update_updated_at();
