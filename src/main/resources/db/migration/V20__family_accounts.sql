-- ============================================================
-- V20: Tài khoản gia đình (Premium)
-- Chủ gói Premium + tối đa 4 thành viên (tổng 5). Tham gia bằng mã mời.
-- Mỗi người chỉ thuộc tối đa 1 gia đình (user_id UNIQUE).
-- Chủ cũng có 1 dòng trong family_members (role OWNER) để truy vấn phạm vi đơn giản.
-- ============================================================
CREATE TABLE IF NOT EXISTS families (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_id    UUID        NOT NULL UNIQUE REFERENCES users (id) ON DELETE CASCADE,
    name        VARCHAR(60) NOT NULL DEFAULT 'Gia đình',
    invite_code VARCHAR(16) NOT NULL UNIQUE,
    created_at  TIMESTAMP   NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS family_members (
    id        UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    family_id UUID        NOT NULL REFERENCES families (id) ON DELETE CASCADE,
    user_id   UUID        NOT NULL UNIQUE REFERENCES users (id) ON DELETE CASCADE,
    role      VARCHAR(10) NOT NULL CHECK (role IN ('OWNER', 'MEMBER')),
    joined_at TIMESTAMP   NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_family_members_family ON family_members (family_id);
