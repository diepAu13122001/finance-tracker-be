package com.diepau1312.financeTrackerBE.service.oauth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Map;
import java.util.Set;

/**
 * Sign in with Apple. Apple gửi kết quả bằng POST (response_mode=form_post) và chỉ gửi tên
 * ở lần đăng nhập đầu tiên (tham số "user"). client_secret là JWT ký ES256 bằng khóa .p8.
 */
@Component
@RequiredArgsConstructor
public class AppleOAuthClient implements OAuthProviderClient {

  static final String AUTHORIZE = "https://appleid.apple.com/auth/authorize";
  static final String TOKEN = "https://appleid.apple.com/auth/token";
  static final String ISSUER = "https://appleid.apple.com";

  private final OAuthProperties props;
  private final OAuthHttp http;
  private final ObjectMapper objectMapper;

  @Override
  public String id() {
    return "apple";
  }

  @Override
  public boolean enabled() {
    return OAuthProperties.present(props.appleClientId, props.appleTeamId, props.appleKeyId, props.applePrivateKey);
  }

  @Override
  public boolean usesFormPost() {
    return true;
  }

  @Override
  public String authorizeUrl(String state, String nonce, String codeChallenge) {
    return OAuthHttp.url(AUTHORIZE, linked(
        "client_id", props.appleClientId,
        "redirect_uri", props.redirectUri(id()),
        "response_type", "code",
        "response_mode", "form_post",
        "scope", "name email",
        "state", state,
        "nonce", nonce));
  }

  @Override
  public OAuthProfile fetchProfile(String code, String codeVerifier, String nonce, Map<String, String> extra) {
    JsonNode token = http.postForm(TOKEN, Map.of(
        "grant_type", "authorization_code",
        "code", code,
        "client_id", props.appleClientId,
        "client_secret", clientSecret(Instant.now()),
        "redirect_uri", props.redirectUri(id())));
    JsonNode c = IdTokenClaims.verify(token.path("id_token").asText(null), Set.of(ISSUER), props.appleClientId, nonce, Instant.now());

    String first = null, last = null;
    String user = extra.get("user");
    if (user != null && !user.isBlank()) {
      try {
        JsonNode name = objectMapper.readTree(user).path("name");
        first = name.path("firstName").asText(null);
        last = name.path("lastName").asText(null);
      } catch (Exception ignored) {
        // tên không bắt buộc
      }
    }
    return new OAuthProfile(id(), c.path("sub").asText(), c.path("email").asText(null),
        IdTokenClaims.bool(c.path("email_verified")), first, last);
  }

  /** client_secret theo yêu cầu của Apple: JWT ES256, hạn ngắn (5 phút) vì tạo mới mỗi lần dùng */
  String clientSecret(Instant now) {
    return Jwts.builder()
        .header().keyId(props.appleKeyId).and()
        .issuer(props.appleTeamId)
        .subject(props.appleClientId)
        .audience().add(ISSUER).and()
        .issuedAt(Date.from(now))
        .expiration(Date.from(now.plusSeconds(300)))
        .signWith(parsePrivateKey(props.applePrivateKey), Jwts.SIG.ES256)
        .compact();
  }

  static PrivateKey parsePrivateKey(String pem) {
    try {
      String base64 = pem.replace("\\n", "\n")
          .replace("-----BEGIN PRIVATE KEY-----", "")
          .replace("-----END PRIVATE KEY-----", "")
          .replaceAll("\\s", "");
      return KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(base64)));
    } catch (Exception e) {
      throw new IllegalStateException("APPLE_PRIVATE_KEY không hợp lệ (cần nội dung file .p8)");
    }
  }

  /** Map giữ thứ tự tham số (Map.of giới hạn 10 cặp và không giữ thứ tự) */
  private static java.util.Map<String, String> linked(String... kv) {
    java.util.LinkedHashMap<String, String> m = new java.util.LinkedHashMap<>();
    for (int i = 0; i < kv.length; i += 2) m.put(kv[i], kv[i + 1]);
    return m;
  }
}
