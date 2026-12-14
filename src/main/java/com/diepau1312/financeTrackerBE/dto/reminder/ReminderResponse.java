package com.diepau1312.financeTrackerBE.dto.reminder;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
public class ReminderResponse {
  private UUID id;
  private String title;
  private String kind;
  private Long amount;
  private LocalDate dueDate;
  private String repeatRule;
  private Integer remindBeforeDays;
  private UUID walletId;
  private UUID categoryId;
  private boolean shared;
  private String note;
  private boolean active;
  private LocalDateTime lastPaidAt;

  /** Số ngày tới hạn (âm = quá hạn) */
  private long daysLeft;
  /** OVERDUE | DUE_TODAY | DUE_SOON | UPCOMING | DONE */
  private String state;
  private boolean mine;
  private String ownerName;
}
