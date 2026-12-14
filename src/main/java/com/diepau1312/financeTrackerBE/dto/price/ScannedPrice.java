package com.diepau1312.financeTrackerBE.dto.price;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;
import java.util.UUID;

/** Kết quả AI đọc 1 ảnh — CHƯA lưu; người dùng xác nhận rồi mới lưu. */
@Data
@Builder
public class ScannedPrice {
  private int index;
  private boolean success;
  private String name;
  private Long price;
  private Long originalPrice;
  private String store;
  private String url;
  private LocalDate observedAt;
  /** Món đang theo dõi có tên gần giống nhất (gợi ý ghép) */
  private UUID matchedWatchId;
  private String matchedWatchName;
  private String errorMessage;
}
