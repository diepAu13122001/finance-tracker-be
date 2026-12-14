package com.diepau1312.financeTrackerBE.service.oauth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Set;

/**
 * Đọc và kiểm tra id_token (OpenID Connect).
 * <p>
 * id_token ở đây luôn nhận TRỰC TIẾP từ token endpoint của nhà cung cấp qua HTTPS, kèm client secret,
 * nên theo OIDC Core §3.1.3.7 có thể dựa vào TLS thay cho kiểm tra chữ ký. Vẫn bắt buộc kiểm tra
 * iss, aud, exp và nonce để token của ứng dụng khác / token cũ / token bị phát lại không dùng được.
 */
public final class IdTokenClaims {

  private static final ObjectMapper MAPPER = new ObjectMapper();
  private static final long CLOCK_SKEW_SECONDS = 60;

  private IdTokenClaims() {
  }

  public static JsonNode verify(String idToken, Set<String> issuers, String audience, String expectedNonce, Instant now) {
    if (idToken == null || idToken.isBlank()) throw fail("thiếu id_token");
    String[] parts = idToken.split("\\.");
    if (parts.length < 2) throw fail("id_token sai định dạng");

    JsonNode claims;
    try {
      claims = MAPPER.readTree(new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8));
    } catch (Exception e) {
      throw fail("không đọc được id_token");
    }

    if (!issuers.contains(claims.path("iss").asText())) throw fail("iss không hợp lệ");
    if (!audienceMatches(claims.path("aud"), audience)) throw fail("aud không khớp");
    long exp = claims.path("exp").asLong(0);
    if (exp == 0 || now.getEpochSecond() > exp + CLOCK_SKEW_SECONDS) throw fail("id_token đã hết hạn");
    if (expectedNonce != null && !expectedNonce.equals(claims.path("nonce").asText(null))) throw fail("nonce không khớp");
    if (claims.path("sub").asText("").isBlank()) throw fail("thiếu sub");
    return claims;
  }

  /** email_verified có thể là boolean (Google) hoặc chuỗi "true" (Apple) */
  public static boolean bool(JsonNode node) {
    return node.isBoolean() ? node.asBoolean() : "true".equalsIgnoreCase(node.asText());
  }

  private static boolean audienceMatches(JsonNode aud, String audience) {
    if (aud.isArray()) {
      for (JsonNode a : aud) if (audience.equals(a.asText())) return true;
      return false;
    }
    return audience.equals(aud.asText());
  }

  private static OAuthException fail(String detail) {
    return new OAuthException(OAuthException.PROVIDER_ERROR, detail);
  }
}
