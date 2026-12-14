package com.diepau1312.financeTrackerBE.service;

import com.diepau1312.financeTrackerBE.dto.auth.AuthResponse;
import com.diepau1312.financeTrackerBE.dto.auth.RefreshRequest;
import com.diepau1312.financeTrackerBE.entity.SubscriptionPlan;
import com.diepau1312.financeTrackerBE.entity.User;
import com.diepau1312.financeTrackerBE.entity.UserSubscription;
import com.diepau1312.financeTrackerBE.exception.AuthException;
import com.diepau1312.financeTrackerBE.repository.SubscriptionPlanRepository;
import com.diepau1312.financeTrackerBE.repository.UserRepository;
import com.diepau1312.financeTrackerBE.repository.UserSubscriptionRepository;
import com.diepau1312.financeTrackerBE.util.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Làm mới token: dùng JwtUtil thật để kiểm tra phân biệt access/refresh. */
@DisplayName("AuthService.refresh()")
class AuthRefreshTest {

  private final UserRepository userRepository = mock(UserRepository.class);
  private final UserSubscriptionRepository subscriptionRepository = mock(UserSubscriptionRepository.class);
  private final JwtUtil jwtUtil = new JwtUtil();
  private AuthService authService;

  private static final String EMAIL = "refresh@test.vn";

  @BeforeEach
  void setUp() {
    ReflectionTestUtils.setField(jwtUtil, "secret", "test-secret-for-unit-tests-only-32-chars-min");
    ReflectionTestUtils.setField(jwtUtil, "expirationMs", 60_000L);
    ReflectionTestUtils.setField(jwtUtil, "refreshExpirationMs", 120_000L);

    authService = new AuthService(userRepository, subscriptionRepository,
        mock(SubscriptionPlanRepository.class),
        new PlanResolver(subscriptionRepository, mock(com.diepau1312.financeTrackerBE.repository.FamilyMemberRepository.class)),
        mock(PasswordEncoder.class), jwtUtil, mock(WalletService.class));

    User user = User.builder().id(UUID.randomUUID()).email(EMAIL).firstName("Lười").build();
    when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
    UserSubscription sub = UserSubscription.builder()
        .user(user).plan(SubscriptionPlan.builder().id("PREMIUM").build()).build();
    when(subscriptionRepository.findByUserId(user.getId())).thenReturn(Optional.of(sub));
  }

  @Test
  @DisplayName("Refresh token hợp lệ → access token mới mang gói hiện tại trong DB")
  void issuesTokenWithCurrentPlan() {
    AuthResponse res = authService.refresh(new RefreshRequest(jwtUtil.generateRefreshToken(EMAIL)));

    assertThat(res.getPlanId()).isEqualTo("PREMIUM");
    assertThat(jwtUtil.extractPlanId(res.getToken())).isEqualTo("PREMIUM");
    assertThat(jwtUtil.isRefreshToken(jwtUtil.extractClaims(res.getRefreshToken()))).isTrue();
  }

  @Test
  @DisplayName("Dùng access token để refresh → bị từ chối")
  void rejectsAccessToken() {
    String access = jwtUtil.generateToken(EMAIL, "FREE");
    assertThatThrownBy(() -> authService.refresh(new RefreshRequest(access)))
        .isInstanceOf(AuthException.class);
  }

  @Test
  @DisplayName("Token rác → bị từ chối")
  void rejectsGarbage() {
    assertThatThrownBy(() -> authService.refresh(new RefreshRequest("not-a-jwt")))
        .isInstanceOf(AuthException.class);
  }
}
