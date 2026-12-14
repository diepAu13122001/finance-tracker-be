package com.diepau1312.financeTrackerBE.service;

import com.diepau1312.financeTrackerBE.entity.HouseholdItem;
import com.diepau1312.financeTrackerBE.entity.User;
import com.diepau1312.financeTrackerBE.entity.UserSubscription;
import com.diepau1312.financeTrackerBE.repository.*;
import com.diepau1312.financeTrackerBE.util.VnTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

/**
 * Các việc chạy định kỳ (giờ Việt Nam):
 * - 08:00 đồ dùng sắp hết hạn (báo cho cả gia đình), nhắc việc tới hạn
 * - 00:00 gói tháng (cũ) hết hạn; 7 ngày trước khi hết hạn thì nhắc gia hạn
 * - 03:00 dọn thông báo đã đọc quá 90 ngày
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ExpiryScheduler {

    private final HouseholdItemRepository householdRepo;
    private final UserSubscriptionRepository subscriptionRepo;
    private final NotificationService notifService;
    private final ReminderService reminderService;
    private final FamilyScope familyScope;
    private final UserRepository userRepo;
    private final NotificationRepository notificationRepo;

    @Scheduled(cron = "0 0 8 * * *", zone = "Asia/Ho_Chi_Minh")
    @Transactional
    public void checkExpiringItems() {
        checkExpiringItems(VnTime.today());
    }

    /** Tách ngày ra tham số để test được. Khóa chống trùng gồm cả ngày hết hạn → sửa hạn thì được nhắc lại. */
    @Transactional
    public void checkExpiringItems(LocalDate today) {
        LocalDate cutoff = today.plusDays(90); // notifyBeforeDays tối đa 90
        List<HouseholdItem> expiringItems = householdRepo.findAllExpiringItems(today, cutoff);

        int created = 0;
        for (HouseholdItem item : expiringItems) {
            long daysLeft = ChronoUnit.DAYS.between(today, item.getExpiryDate());
            if (daysLeft > item.getNotifyBeforeDays())
                continue;

            String message = daysLeft == 0
                    ? item.getName() + " hết hạn hôm nay!"
                    : item.getName() + " còn " + daysLeft + " ngày là hết hạn";
            String key = "ITEM_EXP:" + item.getId() + ":" + item.getExpiryDate();

            // Đồ dùng chung → báo cho mọi người trong nhà
            for (UUID uid : familyScope.userIds(item.getUser().getId())) {
                User u = uid.equals(item.getUser().getId()) ? item.getUser() : userRepo.findById(uid).orElse(null);
                if (u != null && notifService.notify(u, "ITEM_EXPIRING", "Sắp hết hạn: " + item.getName(),
                        message, item.getId(), "/household/" + item.getId(), key)) {
                    created++;
                }
            }
        }
        log.info("Expiry check: {} items, {} notifications", expiringItems.size(), created);
    }

    @Scheduled(cron = "0 5 8 * * *", zone = "Asia/Ho_Chi_Minh")
    public void checkReminders() {
        int created = reminderService.sendDueNotifications(VnTime.today());
        log.info("Reminder check: {} notifications", created);
    }

    /**
     * Gói có hạn (gói tháng cũ) hết hạn → EXPIRED; còn 7 ngày → nhắc gia hạn / chuyển sang trọn đời.
     * Gói trọn đời (expires_at null) không bị ảnh hưởng.
     */
    @Scheduled(cron = "0 0 0 * * *", zone = "Asia/Ho_Chi_Minh")
    @Transactional
    public void checkExpiredSubscriptions() {
        LocalDateTime now = LocalDateTime.now(VnTime.ZONE);
        List<UserSubscription> withExpiry = subscriptionRepo.findAll().stream()
                .filter(s -> "ACTIVE".equals(s.getStatus()) && s.getExpiresAt() != null)
                .toList();

        for (UserSubscription sub : withExpiry) {
            String planName = "PREMIUM".equals(sub.getPlanId()) ? "Premium" : "Plus";
            if (sub.getExpiresAt().isBefore(now)) {
                sub.setStatus("EXPIRED");
                notifService.notify(sub.getUser(), "SUBSCRIPTION_EXPIRING",
                        "Gói " + planName + " đã hết hạn",
                        "Gói " + planName + " của bạn đã hết hạn. Chuyển sang gói trọn đời để dùng mãi không lo gia hạn.",
                        sub.getId(), "/pricing", "SUB_EXPIRED:" + sub.getId() + ":" + sub.getExpiresAt().toLocalDate());
                log.info("Subscription expired: user={}", sub.getUser().getId());
            } else if (sub.getExpiresAt().isBefore(now.plusDays(7))) {
                notifService.notify(sub.getUser(), "SUBSCRIPTION_EXPIRING",
                        "Gói " + planName + " sắp hết hạn",
                        "Gói " + planName + " hết hạn ngày " + sub.getExpiresAt().toLocalDate()
                                + ". Gói trọn đời chỉ cần trả một lần.",
                        sub.getId(), "/pricing", "SUB_SOON:" + sub.getId() + ":" + sub.getExpiresAt().toLocalDate());
            }
        }
    }

    @Scheduled(cron = "0 0 3 * * *", zone = "Asia/Ho_Chi_Minh")
    @Transactional
    public void cleanupOldNotifications() {
        int deleted = notificationRepo.deleteReadOlderThan(LocalDateTime.now(VnTime.ZONE).minusDays(90));
        log.info("Notification cleanup: {} deleted", deleted);
    }
}
