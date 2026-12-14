package com.diepau1312.financeTrackerBE.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.util.UUID;

/** Một món hàng đang theo dõi giá. */
@Entity
@Table(name = "price_watches")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PriceWatch {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  @Column(nullable = false, length = 200)
  private String name;

  /** Tên viết thường, bỏ dấu — dùng để ghép ảnh mới với món đã có */
  @Column(name = "normalized_name", nullable = false, length = 200)
  private String normalizedName;

  @Column(length = 30)
  private String unit;

  @Column(name = "target_price")
  private Long targetPrice;

  @Column(columnDefinition = "TEXT")
  private String notes;

  @CreationTimestamp
  @Column(name = "created_at", updatable = false)
  private LocalDateTime createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at")
  private LocalDateTime updatedAt;
}
