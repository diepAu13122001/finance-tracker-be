package com.diepau1312.financeTrackerBE.service;

import com.diepau1312.financeTrackerBE.entity.HouseholdItem;
import com.diepau1312.financeTrackerBE.entity.HouseholdItem.ItemCategory;
import com.diepau1312.financeTrackerBE.entity.HouseholdItem.ItemStatus;
import com.diepau1312.financeTrackerBE.entity.User;
import com.diepau1312.financeTrackerBE.repository.HouseholdItemRepository;
import com.diepau1312.financeTrackerBE.repository.NotificationRepository;
import com.diepau1312.financeTrackerBE.repository.UserRepository;
import com.diepau1312.financeTrackerBE.repository.UserSubscriptionRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationSchedulerTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 12, 14);

  @Mock
  private HouseholdItemRepository householdRepo;
  @Mock
  private UserSubscriptionRepository subscriptionRepo;
  @Mock
  private NotificationService notifService;
  @Mock
  private ReminderService reminderService;
  @Mock
  private FamilyScope familyScope;
  @Mock
  private UserRepository userRepo;
  @Mock
  private NotificationRepository notificationRepo;

  @InjectMocks
  private ExpiryScheduler scheduler;

  private HouseholdItem item(User user, String name, int daysLeft) {
    return HouseholdItem.builder()
        .id(UUID.randomUUID()).user(user).name(name)
        .category(ItemCategory.SKINCARE).status(ItemStatus.IN_USE)
        .notifyBeforeDays(7).expiryDate(TODAY.plusDays(daysLeft)).build();
  }

  @Test
  @DisplayName("checkExpiringItems() — item còn 3 ngày → tạo notification có khóa theo ngày hết hạn")
  void check_itemExpiringSoon_createsNotification() {
    User user = User.builder().id(UUID.randomUUID()).email("a@b.com").build();
    HouseholdItem item = item(user, "Kem chống nắng", 3);
    when(householdRepo.findAllExpiringItems(any(), any())).thenReturn(List.of(item));
    when(familyScope.userIds(user.getId())).thenReturn(List.of(user.getId()));

    scheduler.checkExpiringItems(TODAY);

    verify(notifService).notify(eq(user), eq("ITEM_EXPIRING"), contains("Kem chống nắng"), contains("3"),
        eq(item.getId()), eq("/household/" + item.getId()),
        eq("ITEM_EXP:" + item.getId() + ":" + item.getExpiryDate()));
  }

  @Test
  @DisplayName("checkExpiringItems() — item còn 15 ngày, ngưỡng 7 → KHÔNG notify")
  void check_itemOutsideThreshold_noNotification() {
    User user = User.builder().id(UUID.randomUUID()).email("a@b.com").build();
    when(householdRepo.findAllExpiringItems(any(), any())).thenReturn(List.of(item(user, "Nước hoa", 15)));

    scheduler.checkExpiringItems(TODAY);

    verify(notifService, never()).notify(any(), any(), any(), any(), any(), any(), any());
  }

  @Test
  @DisplayName("checkExpiringItems() — đồ dùng chung → báo cho cả thành viên gia đình")
  void check_familyMembersAlsoNotified() {
    User owner = User.builder().id(UUID.randomUUID()).email("a@b.com").build();
    User member = User.builder().id(UUID.randomUUID()).email("c@d.com").build();
    HouseholdItem item = item(owner, "Sữa", 1);
    when(householdRepo.findAllExpiringItems(any(), any())).thenReturn(List.of(item));
    when(familyScope.userIds(owner.getId())).thenReturn(List.of(owner.getId(), member.getId()));
    when(userRepo.findById(member.getId())).thenReturn(Optional.of(member));

    scheduler.checkExpiringItems(TODAY);

    verify(notifService).notify(eq(owner), eq("ITEM_EXPIRING"), any(), any(), any(), any(), any());
    verify(notifService).notify(eq(member), eq("ITEM_EXPIRING"), any(), any(), any(), any(), any());
  }

  @Test
  @DisplayName("checkReminders() — gọi ReminderService với ngày hôm nay")
  void checkReminders_delegates() {
    scheduler.checkReminders();
    verify(reminderService).sendDueNotifications(any(LocalDate.class));
  }
}
