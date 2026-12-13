package com.diepau1312.financeTrackerBE.dto.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Ảnh hóa đơn dạng base64 (không có tiền tố data:...). Tối đa ~5 MB ảnh gốc. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AIReceiptRequest {

  @NotBlank
  @Size(max = 7_000_000) // 5 MB ảnh → ~6.7 triệu ký tự base64
  @Pattern(regexp = "^[A-Za-z0-9+/=\\s]+$", message = "Ảnh không hợp lệ")
  private String imageBase64;

  @NotBlank
  @Pattern(regexp = "^image/(jpeg|png|webp|heic|heif)$", message = "Chỉ nhận ảnh JPEG, PNG, WEBP hoặc HEIC")
  private String mimeType;
}
