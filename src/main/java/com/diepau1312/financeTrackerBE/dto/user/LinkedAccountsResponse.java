package com.diepau1312.financeTrackerBE.dto.user;

import java.time.LocalDateTime;
import java.util.List;

/** Các tài khoản mạng xã hội đã liên kết + có mật khẩu chưa (để biết có được gỡ liên kết cuối cùng không). */
public record LinkedAccountsResponse(boolean hasPassword, List<String> availableProviders, List<Item> identities) {

  public record Item(String provider, String email, LocalDateTime linkedAt) {
  }
}
