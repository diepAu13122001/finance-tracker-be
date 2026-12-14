package com.diepau1312.financeTrackerBE.dto.price;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;
import java.util.UUID;

@Data
@Builder
public class PriceRecordResponse {
  private UUID id;
  private UUID watchId;
  private Long price;
  private String store;
  private String url;
  private LocalDate observedAt;
  private String source;
  private String note;
  private String addedBy;
}
