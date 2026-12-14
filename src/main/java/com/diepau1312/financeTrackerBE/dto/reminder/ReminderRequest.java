package com.diepau1312.financeTrackerBE.dto.reminder;

import com.diepau1312.financeTrackerBE.entity.Reminder.Kind;
import com.diepau1312.financeTrackerBE.entity.Reminder.RepeatRule;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.time.LocalDate;
import java.util.UUID;

@Data
public class ReminderRequest {
  @NotBlank
  @Size(max = 120)
  private String title;

  private Kind kind = Kind.OTHER;

  @Min(1)
  @Max(100_000_000_000L)
  private Long amount;

  @NotNull
  private LocalDate dueDate;

  private RepeatRule repeatRule = RepeatRule.MONTHLY;

  @Min(0)
  @Max(30)
  private Integer remindBeforeDays = 3;

  /** Ví trả mặc định; nếu là ví nợ (DEBT) thì đây là khoản nợ cần trả → ghi giao dịch chuyển khoản trả nợ */
  private UUID walletId;

  private UUID categoryId;

  /** Chia sẻ với cả gia đình (ai trong nhà cũng thấy và được nhắc) */
  private Boolean shared = false;

  @Size(max = 1000)
  private String note;
}
