package com.diepau1312.financeTrackerBE.dto.family;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class JoinFamilyRequest {
  @NotBlank
  @Size(min = 6, max = 16)
  private String inviteCode;
}
