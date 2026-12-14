package com.diepau1312.financeTrackerBE.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/** Một lần ghi nhận giá (nhập tay hoặc đọc từ ảnh chụp màn hình). */
@Entity
@Table(name = "price_records")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PriceRecord {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "watch_id", nullable = false)
  private PriceWatch watch;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  @Column(nullable = false)
  private Long price;

  @Column(length = 120)
  private String store;

  @Column(length = 500)
  private String url;

  @Column(name = "observed_at", nullable = false)
  private LocalDate observedAt;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 12)
  @Builder.Default
  private Source source = Source.MANUAL;

  @Column(length = 300)
  private String note;

  @CreationTimestamp
  @Column(name = "created_at", updatable = false)
  private LocalDateTime createdAt;

  public enum Source { MANUAL, SCREENSHOT }
}
