-- ============================================================
-- V21: Nhóm đồ dùng do người dùng tự đặt (giống nhóm ngân sách)
--      + cho phép sửa đánh giá đã lưu.
-- ============================================================
CREATE TABLE IF NOT EXISTS household_groups (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    name       VARCHAR(50) NOT NULL,
    color      VARCHAR(9)  NOT NULL DEFAULT '#6b7280',
    sort_order INT         NOT NULL DEFAULT 0,
    created_at TIMESTAMP   NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_household_groups_user ON household_groups (user_id, sort_order);

ALTER TABLE household_items
    ADD COLUMN IF NOT EXISTS group_id UUID REFERENCES household_groups (id) ON DELETE SET NULL;
CREATE INDEX IF NOT EXISTS idx_household_items_group ON household_items (group_id);

-- Chuyển loại cố định cũ thành nhóm tùy chỉnh cho dữ liệu đang có
INSERT INTO household_groups (user_id, name, color, sort_order)
SELECT DISTINCT h.user_id,
       CASE h.category
           WHEN 'SKINCARE' THEN 'Chăm sóc da'
           WHEN 'HOUSECARE' THEN 'Vệ sinh nhà'
           WHEN 'FOOD' THEN 'Thực phẩm'
           WHEN 'CLOTHES' THEN 'Quần áo'
           ELSE 'Khác' END,
       CASE h.category
           WHEN 'SKINCARE' THEN '#ec4899'
           WHEN 'HOUSECARE' THEN '#3b82f6'
           WHEN 'FOOD' THEN '#22c55e'
           WHEN 'CLOTHES' THEN '#f59e0b'
           ELSE '#6b7280' END,
       CASE h.category
           WHEN 'FOOD' THEN 0
           WHEN 'HOUSECARE' THEN 1
           WHEN 'SKINCARE' THEN 2
           WHEN 'CLOTHES' THEN 3
           ELSE 4 END
FROM household_items h;

UPDATE household_items h
SET group_id = g.id
FROM household_groups g
WHERE g.user_id = h.user_id
  AND h.group_id IS NULL
  AND g.name = CASE h.category
                   WHEN 'SKINCARE' THEN 'Chăm sóc da'
                   WHEN 'HOUSECARE' THEN 'Vệ sinh nhà'
                   WHEN 'FOOD' THEN 'Thực phẩm'
                   WHEN 'CLOTHES' THEN 'Quần áo'
                   ELSE 'Khác' END;

-- Đánh giá: mỗi người 1 đánh giá / món, có thể sửa
ALTER TABLE item_reviews ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP;

DELETE FROM item_reviews r
USING item_reviews newer
WHERE r.item_id = newer.item_id
  AND r.user_id = newer.user_id
  AND (r.reviewed_at, r.id) < (newer.reviewed_at, newer.id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_item_reviews_item_user ON item_reviews (item_id, user_id);
