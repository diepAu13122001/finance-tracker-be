package com.diepau1312.financeTrackerBE.service.oauth;

/** Lỗi trong luồng đăng nhập mạng xã hội. code được gửi về frontend (không chứa chi tiết nội bộ). */
public class OAuthException extends RuntimeException {

  public static final String CANCELLED = "cancelled";
  public static final String INVALID_STATE = "invalid_state";
  public static final String PROVIDER_ERROR = "provider_error";
  public static final String NO_EMAIL = "no_email";
  public static final String EMAIL_UNVERIFIED = "email_unverified";
  public static final String DISABLED = "disabled";
  public static final String ALREADY_LINKED = "already_linked";

  private final String code;

  public OAuthException(String code, String detail) {
    super(detail);
    this.code = code;
  }

  public String code() {
    return code;
  }
}
