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
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Đăng nhập bằng Google / Facebook / Apple theo luồng authorization code, backend nhận callback:
 * <ol>
 *   <li>{@link #start}: tạo state (+ nonce, PKCE), lưu băm state vào DB, trả URL nhà cung cấp.
 *       Controller đặt state vào cookie HttpOnly để ràng buộc với đúng trình duyệt (chống login CSRF).</li>
 *   <li>{@link #complete}: kiểm tra state (khớp cookie, còn hạn, đúng nhà cung cấp, dùng một lần),
 *       đổi code lấy hồ sơ, tìm/gộp/tạo user, phát vé dùng một lần (60 giây).</li>
 *   <li>Frontend nhận vé qua fragment URL (#ticket=…, không gửi lên server/log) và gọi
 *       {@link #exchange} để lấy JWT như đăng nhập thường.</li>
 * </ol>
 */
@Slf4j
@Service
public class OAuthService {

  static final int STATE_TTL_MINUTES = 10;
  static final int TICKET_TTL_SECONDS = 60;

  private final Map<String, OAuthProviderClient> providers = new LinkedHashMap<>();
  private final OAuthStateRepository stateRepo;
  private final OAuthLoginTicketRepository ticketRepo;
  private final UserIdentityRepository identityRepo;
  private final UserRepository userRepo;
  private final AuthService authService;
  private final OAuthProperties props;
  private final Clock clock;
  private final SecureRandom random = new SecureRandom();

  public OAuthService(List<OAuthProviderClient> clients, OAuthStateRepository stateRepo,
                      OAuthLoginTicketRepository ticketRepo, UserIdentityRepository identityRepo,
                      UserRepository userRepo, AuthService authService, OAuthProperties props,
                      Optional<Clock> clock) {
    // Thứ tự hiển thị cố định: Google, Apple, Facebook
    for (String id : List.of("google", "apple", "facebook")) {
      clients.stream().filter(c -> c.id().equals(id)).findFirst().ifPresent(c -> providers.put(id, c));
    }
    this.stateRepo = stateRepo;
    this.ticketRepo = ticketRepo;
    this.identityRepo = identityRepo;
    this.userRepo = userRepo;
    this.authService = authService;
    this.props = props;
    this.clock = clock.orElse(Clock.systemDefaultZone());
  }

  public record StartResult(String redirectUrl, String state, boolean formPost) {
  }

  /** Các nhà cung cấp đã cấu hình đủ (frontend chỉ hiện các nút này) */
  public List<String> enabledProviders() {
    return providers.values().stream().filter(OAuthProviderClient::enabled).map(OAuthProviderClient::id).toList();
  }

  @Transactional
  public StartResult start(String providerId) {
    OAuthProviderClient p = provider(providerId);
    LocalDateTime now = LocalDateTime.now(clock);
    stateRepo.deleteExpired(now);

    String state = randomToken(32);
    String nonce = randomToken(16);
    String verifier = p.usesPkce() ? randomToken(48) : null;
    String challenge = verifier != null ? base64Url(sha256Bytes(verifier)) : null;

    stateRepo.save(OAuthState.builder()
        .stateHash(sha256Hex(state))
        .provider(p.id())
        .codeVerifier(verifier)
        .nonce(nonce)
        .createdAt(now)
        .expiresAt(now.plusMinutes(STATE_TTL_MINUTES))
        .build());
    return new StartResult(p.authorizeUrl(state, nonce, challenge), state, p.usesFormPost());
  }

  /**
   * Xử lý callback. Luôn trả về URL frontend: thành công → #ticket=…, lỗi → #error=mã.
   */
  @Transactional(noRollbackFor = OAuthException.class)
  public String complete(String providerId, String code, String state, String cookieState,
                         String providerError, Map<String, String> extra) {
    try {
      OAuthProviderClient p = provider(providerId);
      OAuthState saved = consumeState(p.id(), state, cookieState);
      if (providerError != null && !providerError.isBlank()) {
        throw new OAuthException(OAuthException.CANCELLED, providerError);
      }
      if (code == null || code.isBlank()) throw new OAuthException(OAuthException.PROVIDER_ERROR, "thiếu code");

      OAuthProfile profile = p.fetchProfile(code, saved.getCodeVerifier(), saved.getNonce(), extra);
      User user = resolveUser(profile);
      return props.frontendUrl + "/auth/callback#ticket=" + issueTicket(user);
    } catch (OAuthException e) {
      log.info("OAuth {} thất bại: {} ({})", providerId, e.code(), e.getMessage());
      return props.frontendUrl + "/auth/callback#error=" + e.code();
    } catch (RuntimeException e) {
      log.warn("OAuth {} lỗi không mong đợi: {}", providerId, e.getClass().getSimpleName());
      return props.frontendUrl + "/auth/callback#error=" + OAuthException.PROVIDER_ERROR;
    }
  }

  /** Đổi vé một lần lấy access + refresh token */
  @Transactional
  public AuthResponse exchange(String ticket) {
    LocalDateTime now = LocalDateTime.now(clock);
    OAuthLoginTicket t = ticketRepo.findById(sha256Hex(ticket == null ? "" : ticket))
        .orElseThrow(() -> new AuthException("Phiên đăng nhập không hợp lệ hoặc đã hết hạn"));
    ticketRepo.delete(t); // dùng một lần, kể cả khi đã hết hạn
    if (t.getExpiresAt().isBefore(now)) {
      throw new AuthException("Phiên đăng nhập không hợp lệ hoặc đã hết hạn");
    }
    return authService.issueTokens(t.getUser(), "Đăng nhập thành công");
  }

  // ─── Nội bộ ────────────────────────────────────────────────────────────────

  OAuthProviderClient provider(String id) {
    OAuthProviderClient p = providers.get(id == null ? "" : id.toLowerCase(Locale.ROOT));
    if (p == null || !p.enabled()) throw new OAuthException(OAuthException.DISABLED, "nhà cung cấp chưa bật: " + id);
    return p;
  }

  private OAuthState consumeState(String providerId, String state, String cookieState) {
    if (state == null || state.isBlank() || cookieState == null
        || !MessageDigest.isEqual(state.getBytes(StandardCharsets.UTF_8), cookieState.getBytes(StandardCharsets.UTF_8))) {
      throw new OAuthException(OAuthException.INVALID_STATE, "state không khớp cookie");
    }
    OAuthState saved = stateRepo.findById(sha256Hex(state))
        .orElseThrow(() -> new OAuthException(OAuthException.INVALID_STATE, "state không tồn tại"));
    stateRepo.delete(saved); // dùng một lần
    if (!saved.getProvider().equals(providerId) || saved.getExpiresAt().isBefore(LocalDateTime.now(clock))) {
      throw new OAuthException(OAuthException.INVALID_STATE, "state hết hạn hoặc sai nhà cung cấp");
    }
    return saved;
  }

  /**
   * 1. Đã liên kết (provider, subject) → user đó.
   * 2. Email trùng tài khoản có sẵn → chỉ gộp khi nhà cung cấp xác nhận email (tránh chiếm tài khoản).
   * 3. Chưa có → tạo tài khoản mới (không mật khẩu, gói FREE, ví mặc định).
   */
  User resolveUser(OAuthProfile profile) {
    Optional<UserIdentity> linked = identityRepo.findByProviderAndSubject(profile.provider(), profile.subject());
    if (linked.isPresent()) return linked.get().getUser();

    String email = profile.email() == null ? null : profile.email().trim().toLowerCase(Locale.ROOT);
    if (email == null || email.isBlank()) throw new OAuthException(OAuthException.NO_EMAIL, "nhà cung cấp không trả email");
    if (!profile.emailVerified()) throw new OAuthException(OAuthException.EMAIL_UNVERIFIED, "email chưa xác minh");

    User user = userRepo.findByEmailIgnoreCase(email).orElse(null);
    if (user != null && identityRepo.findByUserIdAndProvider(user.getId(), profile.provider()).isPresent()) {
      // Tài khoản này đã gắn với một tài khoản khác của cùng nhà cung cấp
      throw new OAuthException(OAuthException.ALREADY_LINKED, "đã liên kết tài khoản khác");
    }
    if (user == null) {
      user = authService.createAccount(email, null, firstNameOf(profile, email), profile.lastName());
    }
    identityRepo.save(UserIdentity.builder()
        .user(user).provider(profile.provider()).subject(profile.subject()).email(email).build());
    return user;
  }

  private String issueTicket(User user) {
    LocalDateTime now = LocalDateTime.now(clock);
    ticketRepo.deleteExpired(now);
    String ticket = randomToken(32);
    ticketRepo.save(OAuthLoginTicket.builder()
        .ticketHash(sha256Hex(ticket)).user(user).createdAt(now).expiresAt(now.plusSeconds(TICKET_TTL_SECONDS)).build());
    return ticket;
  }

  private static String firstNameOf(OAuthProfile profile, String email) {
    if (profile.firstName() != null && !profile.firstName().isBlank()) return profile.firstName();
    String local = email.substring(0, email.indexOf('@'));
    return local.length() > 100 ? local.substring(0, 100) : local;
  }

  private String randomToken(int bytes) {
    byte[] b = new byte[bytes];
    random.nextBytes(b);
    return base64Url(b);
  }

  static String base64Url(byte[] b) {
    return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
  }

  static byte[] sha256Bytes(String s) {
    try {
      return MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  static String sha256Hex(String s) {
    return HexFormat.of().formatHex(sha256Bytes(s));
  }
}
