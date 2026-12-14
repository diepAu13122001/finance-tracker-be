package com.diepau1312.financeTrackerBE.dto.household;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class HouseholdGroupRequest {
  @NotBlank
  @Size(max = 50)
  private String name;

  @Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "màu phải dạng #RRGGBB")
  private String color;
}
