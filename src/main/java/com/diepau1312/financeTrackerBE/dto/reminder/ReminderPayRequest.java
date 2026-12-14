package com.diepau1312.financeTrackerBE.dto.reminder;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.PastOrPresent;
import lombok.Data;

import java.time.LocalDate;
import java.util.UUID;

/** Đánh dấu đã trả kỳ này; tùy chọn ghi luôn giao dịch chi tiêu / trả nợ. */
@Data
public class ReminderPayRequest {
  private boolean createTransaction = false;

  @Min(1)
  private Long amount;

  /** Ví trả tiền (của người bấm). Bỏ trống → dùng ví mặc định của nhắc việc nếu là ví của mình. */
  private UUID walletId;

  @PastOrPresent
  private LocalDate paidDate;
}
