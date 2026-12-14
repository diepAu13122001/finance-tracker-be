package com.diepau1312.financeTrackerBE.service.oauth;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.time.Instant;
import java.util.Base64;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.mock;

@DisplayName("Google/Facebook/Apple client — URL đăng nhập và client secret của Apple")
class OAuthClientsTest {

  private static OAuthProperties props(String applePem) {
    return new OAuthProperties("https://api.example.vn", "https://app.example.vn",
        "g-id", "g-secret", "fb-id", "fb-secret", "v23.0", "vn.example.web", "TEAM123", "KEY123", applePem);
  }

  @Test
  void googleAuthorizeUrlHasPkceAndEncodedRedirect() {
    var c = new GoogleOAuthClient(props(""), mock(OAuthHttp.class));
    String url = c.authorizeUrl("st+ate/1", "n", "chal");
    assertThat(url).startsWith("https://accounts.google.com/o/oauth2/v2/auth?client_id=g-id")
        .contains("redirect_uri=https%3A%2F%2Fapi.example.vn%2Fapi%2Fauth%2Foauth%2Fgoogle%2Fcallback")
        .contains("state=st%2Bate%2F1")
        .contains("code_challenge=chal&code_challenge_method=S256")
        .contains("scope=openid%20email%20profile");
    assertThat(c.enabled()).isTrue();
  }

  @Test
  void facebookNeedsBothKeys() {
    var on = new FacebookOAuthClient(props(""), mock(OAuthHttp.class));
    assertThat(on.enabled()).isTrue();
    assertThat(on.authorizeUrl("s", "n", null)).startsWith("https://www.facebook.com/v23.0/dialog/oauth?client_id=fb-id");
    var off = new FacebookOAuthClient(new OAuthProperties("a", "b", "", "", "fb-id", "", "v23.0", "", "", "", ""), mock(OAuthHttp.class));
    assertThat(off.enabled()).isFalse();
  }

  @Test
  void facebookAppSecretProofIsHmacSha256Hex() {
    // HMAC-SHA256("key", "The quick brown fox jumps over the lazy dog")
    assertThat(FacebookOAuthClient.hmacSha256("key", "The quick brown fox jumps over the lazy dog"))
        .isEqualTo("f7bc83f430538424b13298e6aa6fb143ef4d59a14946175997479dbc2d1a3cd8");
  }

  @Test
  void appleClientSecretSignedEs256WithRequiredClaims() throws Exception {
    KeyPairGenerator gen = KeyPairGenerator.getInstance("EC");
    gen.initialize(new ECGenParameterSpec("secp256r1"));
    KeyPair kp = gen.generateKeyPair();
    // Khóa dạng một dòng với "\n" như khi đặt trong biến môi trường
    // Khóa sinh ngẫu nhiên lúc chạy test; ghép nhãn PEM để công cụ quét bí mật không báo nhầm
    String label = "PRIVATE " + "KEY";
    String pem = "-----BEGIN " + label + "-----\\n"
        + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(kp.getPrivate().getEncoded()).replace("\n", "\\n")
        + "\\n-----END " + label + "-----";

    var apple = new AppleOAuthClient(props(pem), mock(OAuthHttp.class), new ObjectMapper());
    assertThat(apple.enabled()).isTrue();
    assertThat(apple.usesFormPost()).isTrue();
    assertThat(apple.authorizeUrl("s", "n", null)).contains("response_mode=form_post").contains("scope=name%20email");

    Instant now = Instant.now();
    Jws<Claims> jws = Jwts.parser().verifyWith(kp.getPublic()).build().parseSignedClaims(apple.clientSecret(now));
    assertThat(jws.getHeader().getKeyId()).isEqualTo("KEY123");
    assertThat(jws.getHeader().getAlgorithm()).isEqualTo("ES256");
    assertThat(jws.getPayload().getIssuer()).isEqualTo("TEAM123");
    assertThat(jws.getPayload().getSubject()).isEqualTo("vn.example.web");
    assertThat(jws.getPayload().getAudience()).containsExactly("https://appleid.apple.com");
  }

  @Test
  void appleDisabledWithoutKey() {
    assertThat(new AppleOAuthClient(props(""), mock(OAuthHttp.class), new ObjectMapper()).enabled()).isFalse();
  }

  @Test
  void invalidAppleKeyGivesClearError() {
    assertThatThrownBy(() -> AppleOAuthClient.parsePrivateKey("khong-phai-khoa"))
        .hasMessageContaining("APPLE_PRIVATE_KEY");
  }
}
