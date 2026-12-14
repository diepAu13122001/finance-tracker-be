package com.diepau1312.financeTrackerBE.dto.household;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;
import java.util.UUID;

@Data
public class HouseholdGroupOrderRequest {
  @NotNull
  @Size(max = 100)
  private List<UUID> ids;
}
