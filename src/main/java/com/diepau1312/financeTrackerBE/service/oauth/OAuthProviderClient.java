package com.diepau1312.financeTrackerBE.service.oauth;

import java.util.Map;

/** Một nhà cung cấp đăng nhập (Google, Facebook, Apple). */
public interface OAuthProviderClient {

  /** google | facebook | apple */
  String id();

  /** Đủ cấu hình để dùng chưa */
  boolean enabled();

  /** Nhà cung cấp gửi kết quả về bằng POST (Apple form_post) → cookie state cần SameSite=None */
  default boolean usesFormPost() {
    return false;
  }

  /** Có dùng PKCE không */
  default boolean usesPkce() {
    return false;
  }

  /** URL trang đăng nhập của nhà cung cấp */
  String authorizeUrl(String state, String nonce, String codeChallenge);

  /**
   * Đổi authorization code lấy thông tin người dùng (gọi thẳng server nhà cung cấp qua HTTPS).
   *
   * @param extra tham số khác trong callback (vd. Apple gửi "user" chứa tên ở lần đầu)
   */
  OAuthProfile fetchProfile(String code, String codeVerifier, String nonce, Map<String, String> extra);
}
