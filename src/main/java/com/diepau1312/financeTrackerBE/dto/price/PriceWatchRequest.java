package com.diepau1312.financeTrackerBE.dto.price;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class PriceWatchRequest {
  @NotBlank
  @Size(max = 200)
  private String name;

  @Size(max = 30)
  private String unit;

  @Min(1)
  private Long targetPrice;

  @Size(max = 1000)
  private String notes;
}
