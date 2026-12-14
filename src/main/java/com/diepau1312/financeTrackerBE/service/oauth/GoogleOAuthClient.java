package com.diepau1312.financeTrackerBE.service.oauth;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.Set;

/** Đăng nhập Google (OpenID Connect, authorization code + PKCE). */
@Component
@RequiredArgsConstructor
public class GoogleOAuthClient implements OAuthProviderClient {

  static final String AUTHORIZE = "https://accounts.google.com/o/oauth2/v2/auth";
  static final String TOKEN = "https://oauth2.googleapis.com/token";
  static final Set<String> ISSUERS = Set.of("https://accounts.google.com", "accounts.google.com");

  private final OAuthProperties props;
  private final OAuthHttp http;

  @Override
  public String id() {
    return "google";
  }

  @Override
  public boolean enabled() {
    return OAuthProperties.present(props.googleClientId, props.googleClientSecret);
  }

  @Override
  public boolean usesPkce() {
    return true;
  }

  @Override
  public String authorizeUrl(String state, String nonce, String codeChallenge) {
    return OAuthHttp.url(AUTHORIZE, linked(
        "client_id", props.googleClientId,
        "redirect_uri", props.redirectUri(id()),
        "response_type", "code",
        "scope", "openid email profile",
        "state", state,
        "nonce", nonce,
        "code_challenge", codeChallenge,
        "code_challenge_method", "S256",
        "prompt", "select_account"));
  }

  @Override
  public OAuthProfile fetchProfile(String code, String codeVerifier, String nonce, Map<String, String> extra) {
    JsonNode token = http.postForm(TOKEN, Map.of(
        "grant_type", "authorization_code",
        "code", code,
        "client_id", props.googleClientId,
        "client_secret", props.googleClientSecret,
        "redirect_uri", props.redirectUri(id()),
        "code_verifier", codeVerifier));
    JsonNode c = IdTokenClaims.verify(token.path("id_token").asText(null), ISSUERS, props.googleClientId, nonce, Instant.now());
    return new OAuthProfile(id(), c.path("sub").asText(), c.path("email").asText(null),
        IdTokenClaims.bool(c.path("email_verified")),
        c.path("given_name").asText(null), c.path("family_name").asText(null));
  }

  /** Map giữ thứ tự tham số (Map.of giới hạn 10 cặp và không giữ thứ tự) */
  private static java.util.Map<String, String> linked(String... kv) {
    java.util.LinkedHashMap<String, String> m = new java.util.LinkedHashMap<>();
    for (int i = 0; i < kv.length; i += 2) m.put(kv[i], kv[i + 1]);
    return m;
  }
}
