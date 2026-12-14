-- ============================================================
-- V23: Nhắc việc (tiền nhà, trả nợ, hóa đơn...) + hoàn thiện thông báo
-- ============================================================
CREATE TABLE IF NOT EXISTS reminders (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id            UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    title              VARCHAR(120) NOT NULL,
    kind               VARCHAR(20)  NOT NULL DEFAULT 'OTHER'
        CHECK (kind IN ('RENT', 'DEBT', 'BILL', 'SUBSCRIPTION', 'INSURANCE', 'TUITION', 'OTHER')),
    amount             BIGINT CHECK (amount IS NULL OR amount > 0),
    due_date           DATE         NOT NULL,
    -- Ngày gốc trong tháng (vd 31) để lặp hằng tháng không bị trôi 31 → 28 → 28
    anchor_day         SMALLINT     NOT NULL,
    repeat_rule        VARCHAR(10)  NOT NULL DEFAULT 'MONTHLY'
        CHECK (repeat_rule IN ('NONE', 'WEEKLY', 'MONTHLY', 'QUARTERLY', 'YEARLY')),
    remind_before_days INT          NOT NULL DEFAULT 3 CHECK (remind_before_days BETWEEN 0 AND 30),
    wallet_id          UUID REFERENCES wallets (id) ON DELETE SET NULL,
    category_id        UUID REFERENCES categories (id) ON DELETE SET NULL,
    shared             BOOLEAN      NOT NULL DEFAULT FALSE,
    note               TEXT,
    active             BOOLEAN      NOT NULL DEFAULT TRUE,
    last_paid_at       TIMESTAMP,
    created_at         TIMESTAMP    NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMP    NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_reminders_user ON reminders (user_id, active, due_date);
CREATE INDEX IF NOT EXISTS idx_reminders_due ON reminders (active, due_date);

DROP TRIGGER IF EXISTS trigger_reminders_updated_at ON reminders;
CREATE TRIGGER trigger_reminders_updated_at BEFORE UPDATE ON reminders
    FOR EACH ROW EXECUTE FUNCTION update_updated_at();

-- Thông báo: khóa chống trùng theo từng "kỳ" (vd nhắc tiền nhà mỗi tháng 1 lần)
-- và đường dẫn để bấm vào mở đúng màn hình.
ALTER TABLE notifications ADD COLUMN IF NOT EXISTS dedupe_key VARCHAR(150);
ALTER TABLE notifications ADD COLUMN IF NOT EXISTS link VARCHAR(200);
CREATE INDEX IF NOT EXISTS idx_notifications_dedupe ON notifications (user_id, dedupe_key);
