package com.diepau1312.financeTrackerBE.service.oauth;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Map;

/** Đăng nhập Facebook (OAuth 2.0 authorization code + Graph API /me). */
@Component
@RequiredArgsConstructor
public class FacebookOAuthClient implements OAuthProviderClient {

  private final OAuthProperties props;
  private final OAuthHttp http;

  @Override
  public String id() {
    return "facebook";
  }

  @Override
  public boolean enabled() {
    return OAuthProperties.present(props.facebookAppId, props.facebookAppSecret);
  }

  @Override
  public String authorizeUrl(String state, String nonce, String codeChallenge) {
    return OAuthHttp.url("https://www.facebook.com/" + props.facebookGraphVersion + "/dialog/oauth", linked(
        "client_id", props.facebookAppId,
        "redirect_uri", props.redirectUri(id()),
        "response_type", "code",
        "scope", "email,public_profile",
        "state", state));
  }

  @Override
  public OAuthProfile fetchProfile(String code, String codeVerifier, String nonce, Map<String, String> extra) {
    String graph = "https://graph.facebook.com/" + props.facebookGraphVersion;
    // Theo tài liệu Facebook: GET /oauth/access_token (gọi server-to-server qua HTTPS, không log URL)
    JsonNode token = http.get(OAuthHttp.url(graph + "/oauth/access_token", linked(
        "client_id", props.facebookAppId,
        "client_secret", props.facebookAppSecret,
        "redirect_uri", props.redirectUri(id()),
        "code", code)), null);
    String accessToken = token.path("access_token").asText(null);
    if (accessToken == null) throw new OAuthException(OAuthException.PROVIDER_ERROR, "thiếu access_token");

    // appsecret_proof: chứng minh lời gọi đến từ server có app secret
    String url = OAuthHttp.url(graph + "/me", linked(
        "fields", "id,email,first_name,last_name",
        "appsecret_proof", hmacSha256(props.facebookAppSecret, accessToken)));
    JsonNode me = http.get(url, accessToken);
    String subject = me.path("id").asText("");
    if (subject.isBlank()) throw new OAuthException(OAuthException.PROVIDER_ERROR, "thiếu id");
    // Facebook chỉ trả trường email khi email đã được xác nhận
    String email = me.path("email").asText(null);
    return new OAuthProfile(id(), subject, email, email != null,
        me.path("first_name").asText(null), me.path("last_name").asText(null));
  }

  static String hmacSha256(String key, String data) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  /** Map giữ thứ tự tham số (Map.of giới hạn 10 cặp và không giữ thứ tự) */
  private static java.util.Map<String, String> linked(String... kv) {
    java.util.LinkedHashMap<String, String> m = new java.util.LinkedHashMap<>();
    for (int i = 0; i < kv.length; i += 2) m.put(kv[i], kv[i + 1]);
    return m;
  }
}
