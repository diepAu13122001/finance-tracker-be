package com.diepau1312.financeTrackerBE.dto.goal;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class GoalOrderRequest {
  /** Thứ tự mới: id đầu tiên = vị trí 0. */
  @NotNull
  @Size(max = 200)
  private List<UUID> ids;
}
