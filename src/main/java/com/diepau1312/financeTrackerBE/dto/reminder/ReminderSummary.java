package com.diepau1312.financeTrackerBE.dto.reminder;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ReminderSummary {
  private int overdue;
  private int dueIn7Days;
  /** Tổng tiền các khoản tới hạn trong 30 ngày tới (kể cả quá hạn) */
  private long amountDueNext30Days;
  private ReminderResponse next;
}
