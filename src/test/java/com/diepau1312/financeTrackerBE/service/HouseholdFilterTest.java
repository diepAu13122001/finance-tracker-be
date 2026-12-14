package com.diepau1312.financeTrackerBE.service;

import com.diepau1312.financeTrackerBE.entity.HouseholdItem;
import com.diepau1312.financeTrackerBE.entity.HouseholdItem.ItemStatus;
import com.diepau1312.financeTrackerBE.service.HouseholdService.ExpiryWindow;
import com.diepau1312.financeTrackerBE.service.HouseholdService.SortBy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("HouseholdService — lọc theo hạn dùng và sắp xếp")
class HouseholdFilterTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 12, 14);

  private HouseholdItem item(String name, Integer daysLeft, ItemStatus status) {
    return HouseholdItem.builder().name(name).status(status).notifyBeforeDays(7)
        .expiryDate(daysLeft == null ? null : TODAY.plusDays(daysLeft)).build();
  }

  @Test
  @DisplayName("Cửa sổ 7 ngày / 30 ngày / đã hết hạn; món đã dùng hết không tính")
  void expiryWindows() {
    HouseholdItem in3 = item("A", 3, ItemStatus.IN_USE);
    HouseholdItem in20 = item("B", 20, ItemStatus.IN_USE);
    HouseholdItem expired = item("C", -2, ItemStatus.IN_USE);
    HouseholdItem finished = item("D", 2, ItemStatus.FINISHED);

    assertThat(HouseholdService.matchesExpiry(in3, ExpiryWindow.D7, TODAY)).isTrue();
    assertThat(HouseholdService.matchesExpiry(in20, ExpiryWindow.D7, TODAY)).isFalse();
    assertThat(HouseholdService.matchesExpiry(in20, ExpiryWindow.D30, TODAY)).isTrue();
    assertThat(HouseholdService.matchesExpiry(expired, ExpiryWindow.D7, TODAY)).isFalse();
    assertThat(HouseholdService.matchesExpiry(expired, ExpiryWindow.EXPIRED, TODAY)).isTrue();
    assertThat(HouseholdService.matchesExpiry(finished, ExpiryWindow.D7, TODAY)).isFalse();
    assertThat(HouseholdService.matchesExpiry(item("E", null, ItemStatus.IN_USE), ExpiryWindow.NO_EXPIRY, TODAY)).isTrue();
  }

  @Test
  @DisplayName("Sắp xếp 'cần chú ý': quá hạn → sắp hết hạn → cần mua → đang dùng → đã hết")
  void smartSort() {
    HouseholdItem finished = item("Đã hết", null, ItemStatus.FINISHED);
    HouseholdItem normal = item("Bình thường", 60, ItemStatus.IN_USE);
    HouseholdItem restock = item("Cần mua", null, ItemStatus.NEED_RESTOCK);
    HouseholdItem soon = item("Sắp hết hạn", 2, ItemStatus.IN_USE);
    HouseholdItem expired = item("Quá hạn", -1, ItemStatus.IN_USE);
    List<HouseholdItem> list = new ArrayList<>(List.of(finished, normal, restock, soon, expired));

    list.sort(HouseholdService.comparator(SortBy.SMART, TODAY));

    assertThat(list).extracting(HouseholdItem::getName)
        .containsExactly("Quá hạn", "Sắp hết hạn", "Cần mua", "Bình thường", "Đã hết");
  }

  @Test
  @DisplayName("Sắp theo hạn dùng: không có hạn đứng cuối")
  void expirySortNullsLast() {
    List<HouseholdItem> list = new ArrayList<>(List.of(item("X", null, ItemStatus.IN_USE),
        item("Y", 30, ItemStatus.IN_USE), item("Z", 5, ItemStatus.IN_USE)));
    list.sort(HouseholdService.comparator(SortBy.EXPIRY, TODAY));
    assertThat(list).extracting(HouseholdItem::getName).containsExactly("Z", "Y", "X");
  }

  @Test
  @DisplayName("Tìm kiếm bỏ dấu")
  void normalize() {
    assertThat(HouseholdService.normalize("Nước Rửa Chén  Sunlight")).isEqualTo("nuoc rua chen sunlight");
    assertThat(HouseholdService.normalize("Đường")).isEqualTo("duong");
  }
}
