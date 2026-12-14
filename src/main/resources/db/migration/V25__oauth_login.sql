-- Đăng nhập bằng Google / Facebook / Apple

-- Tài khoản chỉ đăng nhập bằng mạng xã hội thì chưa có mật khẩu
ALTER TABLE users ALTER COLUMN password_hash DROP NOT NULL;

-- Liên kết tài khoản app ↔ tài khoản ở nhà cung cấp (mỗi tài khoản nhà cung cấp chỉ gắn với 1 user)
CREATE TABLE user_identities (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID         NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    provider    VARCHAR(20)  NOT NULL,
    subject     VARCHAR(255) NOT NULL,
    email       VARCHAR(255),
    created_at  TIMESTAMP    NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_user_identity_provider_subject UNIQUE (provider, subject),
    CONSTRAINT uq_user_identity_user_provider UNIQUE (user_id, provider)
);
CREATE INDEX idx_user_identities_user ON user_identities(user_id);

-- Trạng thái một lần đăng nhập đang dở (chống CSRF); chỉ lưu băm SHA-256 của state
CREATE TABLE oauth_states (
    state_hash     VARCHAR(64)  PRIMARY KEY,
    provider       VARCHAR(20)  NOT NULL,
    code_verifier  VARCHAR(128),
    nonce          VARCHAR(64),
    expires_at     TIMESTAMP    NOT NULL,
    created_at     TIMESTAMP    NOT NULL DEFAULT NOW()
);

-- Vé đổi lấy token, dùng một lần trong 60 giây; chỉ lưu băm SHA-256
CREATE TABLE oauth_login_tickets (
    ticket_hash  VARCHAR(64) PRIMARY KEY,
    user_id      UUID        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    expires_at   TIMESTAMP   NOT NULL,
    created_at   TIMESTAMP   NOT NULL DEFAULT NOW()
);
