package com.diepau1312.financeTrackerBE.dto.household;

import lombok.Builder;
import lombok.Data;

import java.util.UUID;

@Data
@Builder
public class HouseholdGroupResponse {
  private UUID id;
  private String name;
  private String color;
  private Integer sortOrder;
  private long itemCount;
}
