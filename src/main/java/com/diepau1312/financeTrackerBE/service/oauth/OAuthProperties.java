package com.diepau1312.financeTrackerBE.service.oauth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Cấu hình đăng nhập mạng xã hội — mọi giá trị từ biến môi trường, không có bí mật mặc định.
 * Nhà cung cấp nào thiếu client id/secret thì tự tắt (nút không hiện ở frontend).
 */
@Component
public class OAuthProperties {

  /** URL công khai của backend, dùng làm redirect_uri: {backendUrl}/api/auth/oauth/{provider}/callback */
  public final String backendUrl;
  /** URL frontend để chuyển người dùng về sau khi đăng nhập */
  public final String frontendUrl;

  public final String googleClientId;
  public final String googleClientSecret;

  public final String facebookAppId;
  public final String facebookAppSecret;
  public final String facebookGraphVersion;

  /** Services ID của Sign in with Apple (vd. vn.example.web) */
  public final String appleClientId;
  public final String appleTeamId;
  public final String appleKeyId;
  /** Nội dung file .p8 (PEM, PKCS#8). Có thể viết "\n" thay cho xuống dòng. */
  public final String applePrivateKey;

  public OAuthProperties(
      @Value("${app.oauth.backend-url:http://localhost:8080}") String backendUrl,
      @Value("${app.oauth.frontend-url:http://localhost:5173}") String frontendUrl,
      @Value("${app.oauth.google.client-id:}") String googleClientId,
      @Value("${app.oauth.google.client-secret:}") String googleClientSecret,
      @Value("${app.oauth.facebook.app-id:}") String facebookAppId,
      @Value("${app.oauth.facebook.app-secret:}") String facebookAppSecret,
      @Value("${app.oauth.facebook.graph-version:v23.0}") String facebookGraphVersion,
      @Value("${app.oauth.apple.client-id:}") String appleClientId,
      @Value("${app.oauth.apple.team-id:}") String appleTeamId,
      @Value("${app.oauth.apple.key-id:}") String appleKeyId,
      @Value("${app.oauth.apple.private-key:}") String applePrivateKey) {
    this.backendUrl = trimSlash(backendUrl);
    this.frontendUrl = trimSlash(frontendUrl);
    this.googleClientId = googleClientId;
    this.googleClientSecret = googleClientSecret;
    this.facebookAppId = facebookAppId;
    this.facebookAppSecret = facebookAppSecret;
    this.facebookGraphVersion = facebookGraphVersion;
    this.appleClientId = appleClientId;
    this.appleTeamId = appleTeamId;
    this.appleKeyId = appleKeyId;
    this.applePrivateKey = applePrivateKey;
  }

  public String redirectUri(String provider) {
    return backendUrl + "/api/auth/oauth/" + provider + "/callback";
  }

  static boolean present(String... values) {
    for (String v : values) if (v == null || v.isBlank()) return false;
    return true;
  }

  private static String trimSlash(String s) {
    if (s == null) return "";
    String t = s.trim();
    while (t.endsWith("/")) t = t.substring(0, t.length() - 1);
    return t;
  }
}
