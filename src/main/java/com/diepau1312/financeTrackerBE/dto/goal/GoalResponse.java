package com.diepau1312.financeTrackerBE.dto.goal;

import com.diepau1312.financeTrackerBE.entity.Goal.ChartType;
import com.diepau1312.financeTrackerBE.entity.Transaction.TransactionType;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;
import java.util.UUID;

@Data
@Builder
public class GoalResponse {
  private UUID id;
  private String name;

  private UUID categoryId;
  private String categoryName;
  private String categoryIcon;
  private String categoryColor;
  private TransactionType categoryType;

  private Long targetAmount;
  private Long currentAmount;     // tổng giao dịch của danh mục từ startDate
  private Long remainingAmount;   // max(0, target - current)
  private int progressPercent;    // 0..100 (đã chặn trên)
  private boolean achieved;

  private LocalDate startDate;
  private LocalDate deadline;
  private Long daysLeft;          // null nếu không có hạn; âm nếu quá hạn
  private Long monthlyRequired;   // cần thêm mỗi tháng để kịp hạn; null nếu không có hạn/đã đạt

  private ChartType chartType;
  private boolean pinned;
  private int sortOrder;
}
