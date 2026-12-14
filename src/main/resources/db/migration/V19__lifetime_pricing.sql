-- ============================================================
-- V19: Chuyển sang gói trọn đời (thanh toán một lần)
--  - PLUS    399.000đ trọn đời: nhóm người dùng cần PHÂN TÍCH chi tiêu
--  - PREMIUM 799.000đ trọn đời: dùng đa năng (chi tiêu + quản lý nhà cửa, gia đình 5 người)
--  - Người đã có Plus trọn đời nâng cấp lên Premium chỉ trả phần chênh lệch (400.000đ)
-- Người đang dùng gói tháng cũ vẫn giữ nguyên hạn (expires_at) đã mua.
-- ============================================================
UPDATE subscription_plans
SET price_vnd     = 399000,
    billing_cycle = 'LIFETIME',
    features      = '{"maxTransactions": -1, "maxAiRequestsPerMonth": 30, "maxReminders": -1}'
WHERE id = 'PLUS';

UPDATE subscription_plans
SET price_vnd     = 799000,
    billing_cycle = 'LIFETIME',
    features      = '{"maxTransactions": -1, "maxAiRequestsPerMonth": 300, "maxReminders": -1, "household": true, "priceTracking": true, "family": true, "maxFamilyMembers": 5}'
WHERE id = 'PREMIUM';

UPDATE subscription_plans
SET features = '{"maxTransactions": 50, "maxAiRequestsPerMonth": 0, "maxReminders": 3}'
WHERE id = 'FREE';

-- NEW = mua mới, UPGRADE = nâng cấp Plus → Premium (giá chênh lệch)
ALTER TABLE payment_history
    ADD COLUMN IF NOT EXISTS purchase_type VARCHAR(20) NOT NULL DEFAULT 'NEW';
