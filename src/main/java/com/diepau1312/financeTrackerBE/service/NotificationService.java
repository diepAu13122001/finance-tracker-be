package com.diepau1312.financeTrackerBE.service;

import com.diepau1312.financeTrackerBE.entity.*;
import com.diepau1312.financeTrackerBE.exception.NotFoundException;
import com.diepau1312.financeTrackerBE.repository.*;
import com.diepau1312.financeTrackerBE.security.SecurityUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationService {

    private final NotificationRepository notifRepo;
    private final UserRepository userRepo;

    private UUID currentUserId() {
        return userRepo.findByEmail(SecurityUtil.getCurrentUserEmail())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy user")).getId();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getNotifications(int page, int size, boolean unreadOnly) {
        UUID userId = currentUserId();
        Pageable pageable = PageRequest.of(page, Math.min(Math.max(size, 1), 100));
        var notifPage = unreadOnly
                ? notifRepo.findByUserIdAndIsReadFalseOrderByCreatedAtDesc(userId, pageable)
                : notifRepo.findByUserIdOrderByCreatedAtDesc(userId, pageable);
        long unreadCount = notifRepo.countByUserIdAndIsReadFalse(userId);

        return Map.of(
                "content", notifPage.getContent().stream().map(this::toMap).toList(),
                "totalElements", notifPage.getTotalElements(),
                "last", notifPage.isLast(),
                "unreadCount", unreadCount);
    }

    @Transactional(readOnly = true)
    public long unreadCount() {
        return notifRepo.countByUserIdAndIsReadFalse(currentUserId());
    }

    @Transactional
    public void markAllRead() {
        notifRepo.markAllAsRead(currentUserId());
    }

    @Transactional
    public void markRead(UUID id) {
        Notification n = notifRepo.findByIdAndUserId(id, currentUserId())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy thông báo"));
        n.setIsRead(true);
    }

    @Transactional
    public void delete(UUID id) {
        Notification n = notifRepo.findByIdAndUserId(id, currentUserId())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy thông báo"));
        notifRepo.delete(n);
    }

    @Transactional
    public int deleteRead() {
        return notifRepo.deleteReadByUserId(currentUserId());
    }

    /**
     * Tạo notification, kiểm tra duplicate trước.
     * Idempotent: cùng user + relatedId + type → chỉ tạo 1 lần.
     */
    @Transactional
    public void createIfNotExists(User user, String type, String title,
            String message, UUID relatedId) {
        if (notifRepo.existsByUserIdAndRelatedIdAndType(user.getId(), relatedId, type)) {
            return; // đã có → không tạo duplicate
        }
        notifRepo.save(Notification.builder()
                .user(user).type(type).title(title).message(message).relatedId(relatedId)
                .build());
        log.debug("Created notification: user={}, type={}", user.getId(), type);
    }

    /**
     * Tạo thông báo có khóa chống trùng theo kỳ (dedupeKey) và đường dẫn mở màn hình liên quan.
     * Trả về true nếu thật sự tạo mới.
     */
    @Transactional
    public boolean notify(User user, String type, String title, String message,
            UUID relatedId, String link, String dedupeKey) {
        if (dedupeKey != null && notifRepo.existsByUserIdAndDedupeKey(user.getId(), dedupeKey)) {
            return false;
        }
        notifRepo.save(Notification.builder()
                .user(user).type(type).title(title).message(message)
                .relatedId(relatedId).link(link).dedupeKey(dedupeKey)
                .build());
        return true;
    }

    private Map<String, Object> toMap(Notification n) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", n.getId());
        m.put("type", n.getType());
        m.put("title", n.getTitle() != null ? n.getTitle() : "");
        m.put("message", n.getMessage() != null ? n.getMessage() : "");
        m.put("relatedId", n.getRelatedId() != null ? n.getRelatedId().toString() : "");
        m.put("link", n.getLink() != null ? n.getLink() : defaultLink(n.getType(), n.getRelatedId()));
        m.put("isRead", n.getIsRead());
        m.put("createdAt", n.getCreatedAt());
        return m;
    }

    /** Thông báo cũ chưa có link → suy ra từ loại. */
    static String defaultLink(String type, UUID relatedId) {
        if (type == null) return "/notifications";
        return switch (type) {
            case "ITEM_EXPIRING", "ITEM_RESTOCK" -> relatedId != null ? "/household/" + relatedId : "/household";
            case "SUBSCRIPTION_EXPIRING" -> "/pricing";
            case "REMINDER_DUE", "REMINDER_OVERDUE" -> "/reminders";
            case "FAMILY" -> "/family";
            case "PRICE" -> "/price-tracker";
            default -> "/notifications";
        };
    }
}
