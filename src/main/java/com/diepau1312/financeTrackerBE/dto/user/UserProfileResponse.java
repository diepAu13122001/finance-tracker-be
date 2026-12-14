package com.diepau1312.financeTrackerBE.dto.user;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class UserProfileResponse {
  private String email;
  private String firstName;
  private String lastName;
  private Integer monthStartDay;   // ── THÊM MỚI ──
  private String planId;
  private String planStatus;
  private String expiresAt;
  /** Gói của riêng người dùng (không tính gia đình) */
  private String ownPlanId;
  /** OWN = gói tự mua, FAMILY = Premium nhờ là thành viên gia đình */
  private String planSource;
  /** true nếu gói tự mua là trọn đời (không có ngày hết hạn) */
  private boolean lifetime;
  /** false = tài khoản tạo bằng Google/Facebook/Apple, chưa đặt mật khẩu */
  private boolean hasPassword;
}