package com.diepau1312.financeTrackerBE.dto.price;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;
import java.util.UUID;

/** Ghi 1 mức giá. Có watchId → thêm vào món đó; không có → tạo món mới theo newWatchName. */
@Data
public class PriceRecordRequest {
  private UUID watchId;

  @Size(max = 200)
  private String newWatchName;

  @NotNull
  @Min(1)
  @Max(10_000_000_000L)
  private Long price;

  @Size(max = 120)
  private String store;

  @Size(max = 500)
  private String url;

  private LocalDate observedAt;

  /** MANUAL | SCREENSHOT */
  private String source;

  @Size(max = 300)
  private String note;
}
