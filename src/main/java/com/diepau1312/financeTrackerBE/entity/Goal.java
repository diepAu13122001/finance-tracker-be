package com.diepau1312.financeTrackerBE.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/** Mục tiêu tài chính: 1 danh mục + số tiền cần đạt. */
@Entity
@Table(name = "goals")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Goal {

  public enum ChartType { RING, SLOTH }

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "category_id", nullable = false)
  private Category category;

  @Column(nullable = false, length = 60)
  private String name;

  /** VND — số nguyên, không có phần lẻ. */
  @Column(name = "target_amount", nullable = false)
  private Long targetAmount;

  @Column(name = "start_date", nullable = false)
  private LocalDate startDate;

  private LocalDate deadline;

  @Enumerated(EnumType.STRING)
  @Column(name = "chart_type", nullable = false, length = 10)
  @Builder.Default
  private ChartType chartType = ChartType.RING;

  @Column(nullable = false)
  @Builder.Default
  private boolean pinned = false;

  @Column(name = "sort_order", nullable = false)
  @Builder.Default
  private int sortOrder = 0;

  @CreationTimestamp
  @Column(name = "created_at", updatable = false)
  private LocalDateTime createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at")
  private LocalDateTime updatedAt;
}
