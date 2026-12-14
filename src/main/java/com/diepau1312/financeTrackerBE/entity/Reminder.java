package com.diepau1312.financeTrackerBE.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/** Nhắc việc: tới hạn đóng tiền nhà, trả nợ, hóa đơn... */
@Entity
@Table(name = "reminders")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Reminder {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  @Column(nullable = false, length = 120)
  private String title;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  @Builder.Default
  private Kind kind = Kind.OTHER;

  private Long amount;

  @Column(name = "due_date", nullable = false)
  private LocalDate dueDate;

  @Column(name = "anchor_day", nullable = false)
  private Short anchorDay;

  @Enumerated(EnumType.STRING)
  @Column(name = "repeat_rule", nullable = false, length = 10)
  @Builder.Default
  private RepeatRule repeatRule = RepeatRule.MONTHLY;

  @Column(name = "remind_before_days", nullable = false)
  @Builder.Default
  private Integer remindBeforeDays = 3;

  @Column(name = "wallet_id")
  private UUID walletId;

  @Column(name = "category_id")
  private UUID categoryId;

  @Column(nullable = false)
  @Builder.Default
  private Boolean shared = false;

  @Column(columnDefinition = "TEXT")
  private String note;

  @Column(nullable = false)
  @Builder.Default
  private Boolean active = true;

  @Column(name = "last_paid_at")
  private LocalDateTime lastPaidAt;

  @CreationTimestamp
  @Column(name = "created_at", updatable = false)
  private LocalDateTime createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at")
  private LocalDateTime updatedAt;

  public enum Kind { RENT, DEBT, BILL, SUBSCRIPTION, INSURANCE, TUITION, OTHER }

  public enum RepeatRule { NONE, WEEKLY, MONTHLY, QUARTERLY, YEARLY }

  /** Kỳ kế tiếp sau dueDate hiện tại; null nếu không lặp. */
  public LocalDate nextDueDate() {
    return switch (repeatRule) {
      case NONE -> null;
      case WEEKLY -> dueDate.plusWeeks(1);
      case MONTHLY -> withAnchor(dueDate.plusMonths(1));
      case QUARTERLY -> withAnchor(dueDate.plusMonths(3));
      case YEARLY -> withAnchor(dueDate.plusYears(1));
    };
  }

  private LocalDate withAnchor(LocalDate d) {
    int day = Math.min(anchorDay, d.lengthOfMonth());
    return d.withDayOfMonth(day);
  }
}
