package com.diepau1312.financeTrackerBE.service;

import com.diepau1312.financeTrackerBE.dto.auth.AuthResponse;
import com.diepau1312.financeTrackerBE.dto.auth.LoginRequest;
import com.diepau1312.financeTrackerBE.dto.auth.RefreshRequest;
import com.diepau1312.financeTrackerBE.dto.auth.RegisterRequest;
import com.diepau1312.financeTrackerBE.entity.SubscriptionPlan;
import com.diepau1312.financeTrackerBE.entity.User;
import com.diepau1312.financeTrackerBE.entity.UserSubscription;
import com.diepau1312.financeTrackerBE.exception.AuthException;
import com.diepau1312.financeTrackerBE.repository.SubscriptionPlanRepository;
import com.diepau1312.financeTrackerBE.repository.UserRepository;
import com.diepau1312.financeTrackerBE.repository.UserSubscriptionRepository;
import com.diepau1312.financeTrackerBE.util.JwtUtil;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class AuthService {

  private final UserRepository userRepository;
  private final UserSubscriptionRepository subscriptionRepository;
  private final SubscriptionPlanRepository planRepository;
  private final PlanResolver planResolver;
  private final PasswordEncoder passwordEncoder;
  private final JwtUtil jwtUtil;
  private final WalletService walletService;

  // ─── Register ─────────────────────────────────────────────────────────────
  @Transactional
  public AuthResponse register(RegisterRequest request) {

    // 1. Kiểm tra email đã tồn tại chưa
    if (userRepository.existsByEmail(request.getEmail())) {
      throw new AuthException("Email này đã được đăng ký");
    }

    User user = createAccount(request.getEmail(), passwordEncoder.encode(request.getPassword()),
        request.getFirstName(), request.getLastName());
    // User mới luôn ở gói FREE
    return buildResponse(user, "FREE", "Đăng ký thành công");
  }

  /**
   * Tạo user mới kèm gói FREE và ví "Tiền mặt" mặc định.
   * passwordHash = null khi đăng ký bằng Google/Facebook/Apple.
   */
  @Transactional
  public User createAccount(String email, String passwordHash, String firstName, String lastName) {
    User user = User.builder().email(email).passwordHash(passwordHash).firstName(firstName).lastName(lastName).build();
    userRepository.save(user);

    // Lấy FREE plan từ DB (đã được seed sẵn trong V1 migration)
    SubscriptionPlan freePlan = planRepository.findById("FREE").orElseThrow(() -> new RuntimeException("FREE plan không tìm thấy — kiểm tra seed data"));
    UserSubscription subscription = UserSubscription.builder().user(user).plan(freePlan).status("ACTIVE").startedAt(LocalDateTime.now()).expiresAt(null)  // FREE không bao giờ hết hạn
        .build();

    walletService.createDefaultWallet(user);
    subscriptionRepository.save(subscription);
    return user;
  }

  /** Cấp access + refresh token cho user (gói hiệu lực đọc từ DB). */
  @Transactional(readOnly = true)
  public AuthResponse issueTokens(User user, String message) {
    return buildResponse(user, planResolver.effectivePlan(user), message);
  }

  private AuthResponse buildResponse(User user, String planId, String message) {
    return AuthResponse.builder()
        .token(jwtUtil.generateToken(user.getEmail(), planId))
        .refreshToken(jwtUtil.generateRefreshToken(user.getEmail()))
        .email(user.getEmail())
        .firstName(user.getFirstName())
        .planId(planId)
        .message(message)
        .build();
  }

  // ─── Login ────────────────────────────────────────────────────────────────
  @Transactional(readOnly = true)
  public AuthResponse login(LoginRequest request) {

    // 1. Tìm user theo email
    User user = userRepository.findByEmail(request.getEmail()).orElseThrow(() -> new AuthException("Email hoặc mật khẩu không đúng"));

    // 2. So sánh password
    // Tài khoản chỉ đăng nhập bằng mạng xã hội chưa có mật khẩu
    if (user.getPasswordHash() == null || !passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
      throw new AuthException("Email hoặc mật khẩu không đúng");
    }

    // 3. Gói hiệu lực: gói còn hạn của chính mình, hoặc Premium nhờ tài khoản gia đình
    String planId = planResolver.effectivePlan(user);

    // 4. Tạo JWT
    String token = jwtUtil.generateToken(user.getEmail(), planId);

    return AuthResponse.builder().token(token).refreshToken(jwtUtil.generateRefreshToken(user.getEmail())).email(user.getEmail()).firstName(user.getFirstName()).planId(planId).message("Đăng nhập thành công").build();
  }

  // ─── Refresh ──────────────────────────────────────────────────────────────
  /**
   * Đổi refresh token lấy access token mới. Gói được đọc lại từ DB,
   * nên sau khi nâng cấp gói, token mới mang gói mới ngay.
   */
  @Transactional(readOnly = true)
  public AuthResponse refresh(RefreshRequest request) {
    Claims claims;
    try {
      claims = jwtUtil.extractClaims(request.getRefreshToken());
    } catch (JwtException | IllegalArgumentException e) {
      throw new AuthException("Phiên đăng nhập đã hết hạn");
    }
    if (!jwtUtil.isRefreshToken(claims)) {
      throw new AuthException("Phiên đăng nhập đã hết hạn");
    }

    User user = userRepository.findByEmail(claims.getSubject())
        .orElseThrow(() -> new AuthException("Phiên đăng nhập đã hết hạn"));
    String planId = planResolver.effectivePlan(user);

    return AuthResponse.builder()
        .token(jwtUtil.generateToken(user.getEmail(), planId))
        .refreshToken(jwtUtil.generateRefreshToken(user.getEmail()))
        .email(user.getEmail())
        .firstName(user.getFirstName())
        .planId(planId)
        .build();
  }
}