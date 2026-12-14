package com.diepau1312.financeTrackerBE.service.oauth;

import com.diepau1312.financeTrackerBE.dto.auth.AuthResponse;
import com.diepau1312.financeTrackerBE.entity.OAuthLoginTicket;
import com.diepau1312.financeTrackerBE.entity.OAuthState;
import com.diepau1312.financeTrackerBE.entity.User;
import com.diepau1312.financeTrackerBE.entity.UserIdentity;
import com.diepau1312.financeTrackerBE.exception.AuthException;
import com.diepau1312.financeTrackerBE.repository.OAuthLoginTicketRepository;
import com.diepau1312.financeTrackerBE.repository.OAuthStateRepository;
import com.diepau1312.financeTrackerBE.repository.UserIdentityRepository;
import com.diepau1312.financeTrackerBE.repository.UserRepository;
import com.diepau1312.financeTrackerBE.service.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@DisplayName("OAuthService — đăng nhập Google/Facebook/Apple")
class OAuthServiceTest {

  private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-14T08:00:00Z"), ZoneId.of("UTC"));
  private static final LocalDateTime NOW = LocalDateTime.now(CLOCK);

  private final OAuthStateRepository stateRepo = mock(OAuthStateRepository.class);
  private final OAuthLoginTicketRepository ticketRepo = mock(OAuthLoginTicketRepository.class);
  private final UserIdentityRepository identityRepo = mock(UserIdentityRepository.class);
  private final UserRepository userRepo = mock(UserRepository.class);
  private final AuthService authService = mock(AuthService.class);
  private final OAuthProperties props = new OAuthProperties("https://api.example.vn/", "https://app.example.vn",
      "g-id", "g-secret", "", "", "v23.0", "", "", "", "");
  private final FakeProvider google = new FakeProvider("google", true);
  private final FakeProvider facebook = new FakeProvider("facebook", false);
  private OAuthService service;

  /** Nhà cung cấp giả: trả profile cấu hình sẵn, ghi lại tham số nhận được */
  static class FakeProvider implements OAuthProviderClient {
    final String id;
    final boolean enabled;
    OAuthProfile profile;
    String lastVerifier;
    String lastNonce;
    String lastChallenge;

    FakeProvider(String id, boolean enabled) {
      this.id = id;
      this.enabled = enabled;
    }

    public String id() { return id; }
    public boolean enabled() { return enabled; }
    public boolean usesPkce() { return true; }
    public String authorizeUrl(String state, String nonce, String challenge) {
      lastChallenge = challenge;
      return "https://idp.example/auth?state=" + state;
    }
    public OAuthProfile fetchProfile(String code, String verifier, String nonce, Map<String, String> extra) {
      lastVerifier = verifier;
      lastNonce = nonce;
      return profile;
    }
  }

  @BeforeEach
  void setUp() {
    service = new OAuthService(List.of(facebook, google), stateRepo, ticketRepo, identityRepo, userRepo,
        authService, props, Optional.of(CLOCK));
  }

  /** Lưu state như start() rồi trả state gốc */
  private String startAndCapture() {
    OAuthService.StartResult r = service.start("google");
    ArgumentCaptor<OAuthState> saved = ArgumentCaptor.forClass(OAuthState.class);
    verify(stateRepo).save(saved.capture());
    when(stateRepo.findById(saved.getValue().getStateHash())).thenReturn(Optional.of(saved.getValue()));
    return r.state();
  }

  private User user(String email) {
    return User.builder().id(UUID.randomUUID()).email(email).firstName("Minh").passwordHash("x").build();
  }

  @Test
  @DisplayName("Chỉ liệt kê nhà cung cấp đã cấu hình")
  void enabledProviders() {
    assertThat(service.enabledProviders()).containsExactly("google");
  }

  @Test
  @DisplayName("start: lưu băm của state (không lưu state gốc), PKCE S256, hạn 10 phút")
  void startStoresHashedState() {
    OAuthService.StartResult r = service.start("google");
    ArgumentCaptor<OAuthState> saved = ArgumentCaptor.forClass(OAuthState.class);
    verify(stateRepo).save(saved.capture());
    OAuthState s = saved.getValue();

    assertThat(r.redirectUrl()).contains("state=" + r.state());
    assertThat(s.getStateHash()).isEqualTo(OAuthService.sha256Hex(r.state())).isNotEqualTo(r.state());
    assertThat(s.getCodeVerifier()).isNotBlank();
    assertThat(google.lastChallenge).isEqualTo(OAuthService.base64Url(OAuthService.sha256Bytes(s.getCodeVerifier())));
    assertThat(s.getExpiresAt()).isEqualTo(NOW.plusMinutes(10));
  }

  @Test
  @DisplayName("start nhà cung cấp chưa bật → lỗi disabled")
  void startDisabledProvider() {
    assertThatThrownBy(() -> service.start("facebook"))
        .isInstanceOf(OAuthException.class)
        .extracting(e -> ((OAuthException) e).code()).isEqualTo(OAuthException.DISABLED);
  }

  @Test
  @DisplayName("callback: state không khớp cookie → invalid_state, không gọi nhà cung cấp")
  void stateMustMatchCookie() {
    String state = startAndCapture();
    String url = service.complete("google", "code", state, "cookie-khac", null, Map.of());
    assertThat(url).isEqualTo("https://app.example.vn/auth/callback#error=invalid_state");
    assertThat(google.lastVerifier).isNull();
  }

  @Test
  @DisplayName("callback: thiếu cookie → invalid_state")
  void missingCookie() {
    String state = startAndCapture();
    assertThat(service.complete("google", "code", state, null, null, Map.of())).endsWith("#error=invalid_state");
  }

  @Test
  @DisplayName("callback: state hết hạn → invalid_state và state bị xóa")
  void expiredState() {
    OAuthState expired = OAuthState.builder().stateHash(OAuthService.sha256Hex("s1")).provider("google")
        .expiresAt(NOW.minusSeconds(1)).build();
    when(stateRepo.findById(expired.getStateHash())).thenReturn(Optional.of(expired));

    assertThat(service.complete("google", "code", "s1", "s1", null, Map.of())).endsWith("#error=invalid_state");
    verify(stateRepo).delete(expired);
  }

  @Test
  @DisplayName("callback: state của nhà cung cấp khác → invalid_state")
  void stateOfOtherProvider() {
    OAuthState other = OAuthState.builder().stateHash(OAuthService.sha256Hex("s1")).provider("apple")
        .expiresAt(NOW.plusMinutes(5)).build();
    when(stateRepo.findById(other.getStateHash())).thenReturn(Optional.of(other));
    assertThat(service.complete("google", "code", "s1", "s1", null, Map.of())).endsWith("#error=invalid_state");
  }

  @Test
  @DisplayName("callback: người dùng bấm hủy ở trang nhà cung cấp → cancelled")
  void userCancelled() {
    String state = startAndCapture();
    assertThat(service.complete("google", null, state, state, "access_denied", Map.of())).endsWith("#error=cancelled");
  }

  @Test
  @DisplayName("Đã liên kết → đăng nhập đúng user đó, phát vé 60 giây (chỉ lưu băm)")
  void existingIdentityLogsIn() {
    User u = user("minh@x.vn");
    google.profile = new OAuthProfile("google", "sub-1", "minh@x.vn", true, "Minh", null);
    when(identityRepo.findByProviderAndSubject("google", "sub-1"))
        .thenReturn(Optional.of(UserIdentity.builder().user(u).provider("google").subject("sub-1").build()));
    String state = startAndCapture();

    String url = service.complete("google", "code", state, state, null, Map.of());

    assertThat(url).startsWith("https://app.example.vn/auth/callback#ticket=");
    String ticket = url.substring(url.indexOf("=") + 1);
    ArgumentCaptor<OAuthLoginTicket> t = ArgumentCaptor.forClass(OAuthLoginTicket.class);
    verify(ticketRepo).save(t.capture());
    assertThat(t.getValue().getTicketHash()).isEqualTo(OAuthService.sha256Hex(ticket));
    assertThat(t.getValue().getUser()).isSameAs(u);
    assertThat(t.getValue().getExpiresAt()).isEqualTo(NOW.plusSeconds(60));
    assertThat(google.lastNonce).isNotBlank();
    verify(authService, never()).createAccount(any(), any(), any(), any());
  }

  @Test
  @DisplayName("Email đã xác minh trùng tài khoản có sẵn → gộp (liên kết), không tạo tài khoản mới")
  void verifiedEmailLinksExistingAccount() {
    User u = user("minh@x.vn");
    when(userRepo.findByEmailIgnoreCase("minh@x.vn")).thenReturn(Optional.of(u));

    User result = service.resolveUser(new OAuthProfile("google", "sub-2", "Minh@X.vn", true, "Minh", null));

    assertThat(result).isSameAs(u);
    ArgumentCaptor<UserIdentity> id = ArgumentCaptor.forClass(UserIdentity.class);
    verify(identityRepo).save(id.capture());
    assertThat(id.getValue().getSubject()).isEqualTo("sub-2");
    assertThat(id.getValue().getEmail()).isEqualTo("minh@x.vn");
    verify(authService, never()).createAccount(any(), any(), any(), any());
  }

  @Test
  @DisplayName("Email chưa xác minh → từ chối, không gộp vào tài khoản có sẵn")
  void unverifiedEmailRejected() {
    assertThatThrownBy(() -> service.resolveUser(new OAuthProfile("google", "s", "minh@x.vn", false, null, null)))
        .isInstanceOf(OAuthException.class)
        .extracting(e -> ((OAuthException) e).code()).isEqualTo(OAuthException.EMAIL_UNVERIFIED);
    verify(identityRepo, never()).save(any());
  }

  @Test
  @DisplayName("Không có email → no_email")
  void noEmail() {
    assertThatThrownBy(() -> service.resolveUser(new OAuthProfile("facebook", "s", null, false, null, null)))
        .extracting(e -> ((OAuthException) e).code()).isEqualTo(OAuthException.NO_EMAIL);
  }

  @Test
  @DisplayName("Tài khoản đã gắn với tài khoản Google khác → already_linked")
  void alreadyLinkedToAnotherSubject() {
    User u = user("minh@x.vn");
    when(userRepo.findByEmailIgnoreCase("minh@x.vn")).thenReturn(Optional.of(u));
    when(identityRepo.findByUserIdAndProvider(u.getId(), "google"))
        .thenReturn(Optional.of(UserIdentity.builder().subject("sub-cu").build()));

    assertThatThrownBy(() -> service.resolveUser(new OAuthProfile("google", "sub-moi", "minh@x.vn", true, null, null)))
        .extracting(e -> ((OAuthException) e).code()).isEqualTo(OAuthException.ALREADY_LINKED);
  }

  @Test
  @DisplayName("Người mới → tạo tài khoản không mật khẩu, tên lấy từ email nếu nhà cung cấp không gửi")
  void newUserCreated() {
    User created = user("lan@x.vn");
    when(authService.createAccount(eq("lan@x.vn"), isNull(), eq("lan"), isNull())).thenReturn(created);

    User result = service.resolveUser(new OAuthProfile("apple", "sub-3", "lan@x.vn", true, null, null));

    assertThat(result).isSameAs(created);
    verify(identityRepo).save(argThat(i -> i.getProvider().equals("apple") && i.getUser() == created));
  }

  @Test
  @DisplayName("Đổi vé: dùng một lần, xóa ngay")
  void exchangeTicketOnce() {
    User u = user("minh@x.vn");
    OAuthLoginTicket t = OAuthLoginTicket.builder().ticketHash(OAuthService.sha256Hex("tk")).user(u)
        .expiresAt(NOW.plusSeconds(30)).build();
    when(ticketRepo.findById(t.getTicketHash())).thenReturn(Optional.of(t));
    AuthResponse ok = AuthResponse.builder().token("jwt").build();
    when(authService.issueTokens(eq(u), anyString())).thenReturn(ok);

    assertThat(service.exchange("tk")).isSameAs(ok);
    verify(ticketRepo).delete(t);
  }

  @Test
  @DisplayName("Đổi vé hết hạn hoặc không tồn tại → AuthException")
  void exchangeExpiredOrUnknown() {
    OAuthLoginTicket t = OAuthLoginTicket.builder().ticketHash(OAuthService.sha256Hex("tk")).user(user("a@x.vn"))
        .expiresAt(NOW.minusSeconds(1)).build();
    when(ticketRepo.findById(t.getTicketHash())).thenReturn(Optional.of(t));

    assertThatThrownBy(() -> service.exchange("tk")).isInstanceOf(AuthException.class);
    verify(ticketRepo).delete(t);
    assertThatThrownBy(() -> service.exchange("khong-co")).isInstanceOf(AuthException.class);
    verify(authService, never()).issueTokens(any(), any());
  }
}
