package com.diepau1312.financeTrackerBE.dto.price;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class PriceRecordBatchRequest {
  @NotEmpty
  @Size(max = 30)
  private List<@Valid PriceRecordRequest> records;
}
