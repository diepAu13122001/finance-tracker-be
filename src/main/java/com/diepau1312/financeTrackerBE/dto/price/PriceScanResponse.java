package com.diepau1312.financeTrackerBE.dto.price;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class PriceScanResponse {
  private List<ScannedPrice> results;
  private int aiUnitsUsed;
}
