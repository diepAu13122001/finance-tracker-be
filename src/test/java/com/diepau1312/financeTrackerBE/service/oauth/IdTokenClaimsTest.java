package com.diepau1312.financeTrackerBE.service.oauth;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Set;

import static org.assertj.core.api.Assertions.*;

@DisplayName("IdTokenClaims — kiểm tra iss/aud/exp/nonce của id_token")
class IdTokenClaimsTest {

  private static final Instant NOW = Instant.parse("2026-12-14T08:00:00Z");
  private static final Set<String> ISS = Set.of("https://accounts.google.com");

  private static String token(String json) {
    Base64.Encoder enc = Base64.getUrlEncoder().withoutPadding();
    return enc.encodeToString("{\"alg\":\"RS256\"}".getBytes(StandardCharsets.UTF_8)) + "."
        + enc.encodeToString(json.getBytes(StandardCharsets.UTF_8)) + ".sig";
  }

  private static String claims(String iss, String aud, long exp, String nonce) {
    return "{\"iss\":\"" + iss + "\",\"aud\":" + aud + ",\"exp\":" + exp + ",\"nonce\":\"" + nonce
        + "\",\"sub\":\"123\",\"email\":\"a@x.vn\",\"email_verified\":true}";
  }

  @Test
  void validToken() {
    var c = IdTokenClaims.verify(token(claims("https://accounts.google.com", "\"cid\"", NOW.getEpochSecond() + 60, "n1")),
        ISS, "cid", "n1", NOW);
    assertThat(c.path("sub").asText()).isEqualTo("123");
    assertThat(IdTokenClaims.bool(c.path("email_verified"))).isTrue();
  }

  @Test
  void audienceArrayAccepted() {
    assertThatCode(() -> IdTokenClaims.verify(token(claims("https://accounts.google.com", "[\"khac\",\"cid\"]",
        NOW.getEpochSecond() + 60, "n1")), ISS, "cid", "n1", NOW)).doesNotThrowAnyException();
  }

  @Test
  void wrongIssuerAudienceNonceOrExpired() {
    long ok = NOW.getEpochSecond() + 60;
    assertThatThrownBy(() -> IdTokenClaims.verify(token(claims("https://evil.example", "\"cid\"", ok, "n1")), ISS, "cid", "n1", NOW))
        .isInstanceOf(OAuthException.class);
    assertThatThrownBy(() -> IdTokenClaims.verify(token(claims("https://accounts.google.com", "\"app-khac\"", ok, "n1")), ISS, "cid", "n1", NOW))
        .isInstanceOf(OAuthException.class);
    assertThatThrownBy(() -> IdTokenClaims.verify(token(claims("https://accounts.google.com", "\"cid\"", ok, "n-khac")), ISS, "cid", "n1", NOW))
        .isInstanceOf(OAuthException.class);
    assertThatThrownBy(() -> IdTokenClaims.verify(token(claims("https://accounts.google.com", "\"cid\"", NOW.getEpochSecond() - 120, "n1")), ISS, "cid", "n1", NOW))
        .isInstanceOf(OAuthException.class);
    assertThatThrownBy(() -> IdTokenClaims.verify("khong-phai-jwt", ISS, "cid", "n1", NOW))
        .isInstanceOf(OAuthException.class);
  }

  @Test
  void appleStringBoolean() {
    assertThat(IdTokenClaims.bool(new com.fasterxml.jackson.databind.node.TextNode("true"))).isTrue();
    assertThat(IdTokenClaims.bool(new com.fasterxml.jackson.databind.node.TextNode("false"))).isFalse();
  }
}
