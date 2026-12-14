package com.diepau1312.financeTrackerBE.dto.household;

import com.diepau1312.financeTrackerBE.entity.HouseholdItem.ItemCategory;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class HouseholdItemRequest {

  @NotBlank
  @Size(max = 200)
  private String name;

  @Size(max = 100)
  private String brand;

  /** Loại cố định cũ (dùng cho AI phân loại) — không bắt buộc, mặc định OTHER */
  private ItemCategory category = ItemCategory.OTHER;

  /** Nhóm tùy chỉnh của người dùng; null = chưa phân nhóm */
  private java.util.UUID groupId;

  @Min(0)
  private Long price;

  private LocalDate purchaseDate;
  private LocalDate expiryDate;

  @DecimalMin("0")
  private BigDecimal quantity;

  @Size(max = 20)
  private String unit;

  @Min(1)
  @Max(90)
  private Integer notifyBeforeDays = 7;

  private String notes;

/**
 * Nếu true: tự động tạo một giao dịch EXPENSE tương ứng
 * với category "Mua sắm" khi lưu item này.
 */
private boolean linkToTransaction = false;
}