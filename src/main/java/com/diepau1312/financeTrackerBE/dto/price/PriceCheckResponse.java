package com.diepau1312.financeTrackerBE.dto.price;

import lombok.Builder;
import lombok.Data;

/** "Mua giá này có rẻ nhất 3 tháng không?" */
@Data
@Builder
public class PriceCheckResponse {
  private long price;
  private Long min90;
  private String min90Store;
  private Long avg90;
  /** BEST | GOOD | HIGH | NO_DATA */
  private String verdict;
  private Double aboveMinPercent;
  private String message;
}
