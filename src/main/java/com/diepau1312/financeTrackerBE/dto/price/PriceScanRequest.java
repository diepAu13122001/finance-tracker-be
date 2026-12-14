package com.diepau1312.financeTrackerBE.dto.price;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Nhiều ảnh chụp màn hình cùng lúc (tối đa 8). Ảnh chỉ gửi tới AI, không lưu. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PriceScanRequest {

  @NotEmpty
  @Size(max = 8, message = "Tối đa 8 ảnh mỗi lần")
  private List<@Valid Image> images;

  @Data
  @NoArgsConstructor
  @AllArgsConstructor
  public static class Image {
    @NotBlank
    @Size(max = 4_000_000) // FE nén ảnh trước khi gửi (~≤ 3 MB)
    @Pattern(regexp = "^[A-Za-z0-9+/=\\s]+$", message = "Ảnh không hợp lệ")
    private String imageBase64;

    @NotBlank
    @Pattern(regexp = "^image/(jpeg|png|webp)$", message = "Chỉ nhận ảnh JPEG, PNG hoặc WEBP")
    private String mimeType;
  }
}
