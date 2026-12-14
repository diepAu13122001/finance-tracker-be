package com.diepau1312.financeTrackerBE.dto.household;

import com.diepau1312.financeTrackerBE.entity.HouseholdGroup;
import com.diepau1312.financeTrackerBE.entity.HouseholdItem;
import com.diepau1312.financeTrackerBE.entity.HouseholdItem.ItemCategory;
import com.diepau1312.financeTrackerBE.entity.HouseholdItem.ItemStatus;
import com.diepau1312.financeTrackerBE.util.VnTime;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Data
@Builder
public class HouseholdItemResponse {
    private UUID id;
    private String name;
    private String brand;
    private ItemCategory category;
    private String aiCategory;
    private Long price;
    private LocalDate purchaseDate;
    private LocalDate expiryDate;
    private BigDecimal quantity;
    private String unit;
    private ItemStatus status;
    private Integer notifyBeforeDays;
    private String notes;
    private LocalDateTime createdAt;

    // ── Nhóm tùy chỉnh ──────────────────────────────────────────────────────
    private UUID groupId;
    private String groupName;
    private String groupColor;

    // ── Gia đình ────────────────────────────────────────────────────────────
    /** Tên người đã thêm món này (hữu ích khi dùng chung trong gia đình) */
    private String addedBy;
    private boolean addedByMe;

    /** Đánh giá của chính người đang xem (null nếu chưa đánh giá) */
    private ReviewResponse myReview;

    // ── Computed fields ──────────────────────────────────────────────────────
    /** Số ngày còn lại đến hạn (âm = đã quá hạn) */
    private Long daysUntilExpiry;
    /** true nếu hết hạn trong vòng notifyBeforeDays */
    private boolean expiringSoon;
    /** true nếu đã quá hạn */
    private boolean expired;

    public static HouseholdItemResponse from(HouseholdItem item) {
        return from(item, null, null, null);
    }

    public static HouseholdItemResponse from(HouseholdItem item, UUID currentUserId,
                                             String addedBy, ReviewResponse myReview) {
        Long daysUntil = null;
        boolean expiringSoon = false;
        boolean expired = false;

        if (item.getExpiryDate() != null) {
            long d = ChronoUnit.DAYS.between(VnTime.today(), item.getExpiryDate());
            daysUntil = d;
            expired = d < 0;
            int notifyBefore = item.getNotifyBeforeDays() != null ? item.getNotifyBeforeDays() : 7;
            expiringSoon = !expired && d <= notifyBefore;
        }

        HouseholdGroup g = item.getGroup();
        UUID ownerId = item.getUser() != null ? item.getUser().getId() : null;

        return HouseholdItemResponse.builder()
                .id(item.getId())
                .name(item.getName())
                .brand(item.getBrand())
                .category(item.getCategory())
                .aiCategory(item.getAiCategory())
                .price(item.getPrice())
                .purchaseDate(item.getPurchaseDate())
                .expiryDate(item.getExpiryDate())
                .quantity(item.getQuantity())
                .unit(item.getUnit())
                .status(item.getStatus())
                .notifyBeforeDays(item.getNotifyBeforeDays())
                .notes(item.getNotes())
                .createdAt(item.getCreatedAt())
                .groupId(g != null ? g.getId() : null)
                .groupName(g != null ? g.getName() : null)
                .groupColor(g != null ? g.getColor() : null)
                .addedBy(addedBy)
                .addedByMe(currentUserId == null || currentUserId.equals(ownerId))
                .myReview(myReview)
                .daysUntilExpiry(daysUntil)
                .expiringSoon(expiringSoon)
                .expired(expired)
                .build();
    }
}
