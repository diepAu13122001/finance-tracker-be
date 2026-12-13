package com.diepau1312.financeTrackerBE.dto.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AIParseRequest {
  // Text người dùng nhập: "ăn sáng 45k", "lương tháng 20tr"
  @NotBlank
  @Size(max = 500)
  private String text;
  // Key Gemini lấy ở server (app.gemini.api-key), client không gửi key.
}