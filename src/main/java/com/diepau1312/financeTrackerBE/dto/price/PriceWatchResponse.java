package com.diepau1312.financeTrackerBE.dto.price;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Một món đang theo dõi + thống kê 90 ngày gần nhất (tính từ dữ liệu đã lưu, không gọi AI). */
@Data
@Builder
public class PriceWatchResponse {
  private UUID id;
  private String name;
  private String unit;
  private Long targetPrice;
  private String notes;

  private Long latestPrice;
  private String latestStore;
  private LocalDate latestObservedAt;

  /** Thấp nhất / cao nhất / trung bình trong 90 ngày */
  private Long min90;
  private String min90Store;
  private LocalDate min90At;
  private Long max90;
  private Long avg90;
  private int count90;
  private int totalRecords;

  /** BEST | GOOD | HIGH | NO_DATA — giá mới nhất so với mức thấp nhất 90 ngày */
  private String verdict;
  /** Giá mới nhất cao hơn mức thấp nhất bao nhiêu % */
  private Double aboveMinPercent;
  private boolean targetReached;

  /** Chỉ có khi xem chi tiết */
  private List<PriceRecordResponse> records;
}
