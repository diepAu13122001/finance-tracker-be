package com.diepau1312.financeTrackerBE.dto.household;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

/** Một dòng thống kê: chi tiêu đồ dùng của một nhóm trong một tháng. */
@Data
@NoArgsConstructor
public class HouseholdAnalyticsDTO {

  // Chuỗi tháng dạng "YYYY-MM" (ví dụ "2026-06") — dùng làm trục X của biểu đồ
  private String month;
  /** null = món chưa phân nhóm */
  private UUID groupId;
  private String groupName;
  private String groupColor;
  private Long totalSpent;
  private Long itemCount;

  // Constructor để JPQL "SELECT new ..." map trực tiếp kết quả query vào DTO
  public HouseholdAnalyticsDTO(String month, UUID groupId, String groupName, String groupColor,
                               Long totalSpent, Long itemCount) {
    this.month = month;
    this.groupId = groupId;
    this.groupName = groupName;
    this.groupColor = groupColor;
    this.totalSpent = totalSpent;
    this.itemCount = itemCount;
  }
}
