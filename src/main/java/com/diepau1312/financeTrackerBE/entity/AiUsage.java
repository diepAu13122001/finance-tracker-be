package com.diepau1312.financeTrackerBE.entity;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;
import java.util.UUID;

/** Số lượt gọi AI của 1 người trong 1 tháng. */
@Entity
@Table(name = "ai_usage")
@IdClass(AiUsage.Key.class)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiUsage {

  @Id
  @Column(name = "user_id")
  private UUID userId;

  @Id
  @Column(length = 7)
  private String period;

  @Column(name = "request_count", nullable = false)
  @Builder.Default
  private Integer requestCount = 0;

  @Data
  @NoArgsConstructor
  @AllArgsConstructor
  public static class Key implements Serializable {
    private UUID userId;
    private String period;
  }
}
