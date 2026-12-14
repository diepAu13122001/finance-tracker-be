package com.diepau1312.financeTrackerBE.service;

import com.diepau1312.financeTrackerBE.dto.user.*;
import com.diepau1312.financeTrackerBE.entity.User;
import com.diepau1312.financeTrackerBE.exception.AuthException;
import com.diepau1312.financeTrackerBE.repository.UserRepository;
import com.diepau1312.financeTrackerBE.repository.UserSubscriptionRepository;
import com.diepau1312.financeTrackerBE.security.SecurityUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserService {

  private final UserRepository userRepository;
  private final UserSubscriptionRepository subscriptionRepository;
  private final PasswordEncoder passwordEncoder;
  private final PlanResolver planResolver;

  private User getCurrentUser() {
    return userRepository.findByEmail(SecurityUtil.getCurrentUserEmail())
        .orElseThrow(() -> new RuntimeException("Không tìm thấy user"));
  }

  @Transactional(readOnly = true)
  public UserProfileResponse getProfile() {
    User user = getCurrentUser();
    var sub = subscriptionRepository.findByUserId(user.getId()).orElse(null);
    String ownPlan = planResolver.ownPlan(user.getId());
    String effective = planResolver.effectivePlan(user);

    return UserProfileResponse.builder()
        .email(user.getEmail())
        .firstName(user.getFirstName())
        .lastName(user.getLastName())
        .monthStartDay(user.getMonthStartDay() != null ? user.getMonthStartDay() : 1)
        .planId(effective)
        .ownPlanId(ownPlan)
        .hasPassword(user.getPasswordHash() != null)
        .planSource(effective.equals(ownPlan) ? "OWN" : "FAMILY")
        .lifetime(!"FREE".equals(ownPlan) && sub != null && sub.getExpiresAt() == null)
        .planStatus(sub != null ? sub.getStatus() : "ACTIVE")
        .expiresAt(sub != null && sub.getExpiresAt() != null ? sub.getExpiresAt().toString() : null)
        .build();
  }

  @Transactional
  public UserProfileResponse updateProfile(UpdateProfileRequest request) {
    User user = getCurrentUser();
    user.setFirstName(request.getFirstName());
    user.setLastName(request.getLastName());

    // ── FIX LỖI #2: cho phép update monthStartDay ──
    if (request.getMonthStartDay() != null) {
      int day = request.getMonthStartDay();
      if (day < 1 || day > 28) {
        throw new AuthException("Ngày bắt đầu tháng phải từ 1 đến 28");
      }
      user.setMonthStartDay(day);
    }

    userRepository.save(user);
    return getProfile();
  }

  @Transactional
  public void changePassword(ChangePasswordRequest request) {
    User user = getCurrentUser();

    // Tài khoản tạo bằng mạng xã hội chưa có mật khẩu: được đặt mật khẩu lần đầu không cần mật khẩu cũ
    if (user.getPasswordHash() != null && (request.getCurrentPassword() == null
        || !passwordEncoder.matches(request.getCurrentPassword(), user.getPasswordHash()))) {
      throw new AuthException("Mật khẩu hiện tại không đúng");
    }

    user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
    userRepository.save(user);
  }
}