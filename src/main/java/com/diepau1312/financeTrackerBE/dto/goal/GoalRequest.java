package com.diepau1312.financeTrackerBE.dto.goal;

import com.diepau1312.financeTrackerBE.entity.Goal.ChartType;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GoalRequest {

  /** Bỏ trống → dùng tên danh mục. */
  @Size(max = 60)
  private String name;

  @NotNull
  private UUID categoryId;

  @NotNull
  @Positive
  @Max(1_000_000_000_000L)
  private Long targetAmount;

  /** Bỏ trống → hôm nay. */
  private LocalDate startDate;

  private LocalDate deadline;

  /** Bỏ trống → RING. */
  private ChartType chartType;

  private Boolean pinned;
}
