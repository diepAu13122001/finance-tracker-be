package com.diepau1312.financeTrackerBE.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class OAuthExchangeRequest {
  @NotBlank
  @Size(max = 128)
  private String ticket;
}
