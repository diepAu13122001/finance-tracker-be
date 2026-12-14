package com.diepau1312.financeTrackerBE.dto.family;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class FamilyNameRequest {
  @NotBlank
  @Size(max = 60)
  private String name;
}
