-- ============================================================
-- V18: Mục tiêu tài chính (Plus+)
-- Mỗi mục tiêu gắn với 1 danh mục + số tiền cần đạt.
-- Tiến độ = tổng giao dịch của danh mục (kể cả danh mục con) từ start_date.
-- (Bảng goals cũ đã đổi thành wallets ở V9 — bảng này là bảng mới.)
-- ============================================================
CREATE TABLE IF NOT EXISTS goals (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid (),
    user_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    category_id UUID NOT NULL REFERENCES categories (id) ON DELETE CASCADE,
    name VARCHAR(60) NOT NULL,
    target_amount BIGINT NOT NULL CHECK (target_amount > 0),
    start_date DATE NOT NULL,
    deadline DATE,
    -- Dạng biểu đồ tiến trình hiển thị trên trang chủ
    chart_type VARCHAR(10) NOT NULL DEFAULT 'RING' CHECK (chart_type IN ('RING', 'SLOTH')),
    pinned BOOLEAN NOT NULL DEFAULT FALSE,
    sort_order INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT NOW (),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW (),
    CONSTRAINT goals_deadline_check CHECK (deadline IS NULL OR deadline >= start_date)
);

CREATE INDEX IF NOT EXISTS idx_goals_user_order ON goals (user_id, sort_order);
