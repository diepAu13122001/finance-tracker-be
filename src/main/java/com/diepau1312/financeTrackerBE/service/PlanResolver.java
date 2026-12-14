package com.diepau1312.financeTrackerBE.service;

import com.diepau1312.financeTrackerBE.entity.Family;
import com.diepau1312.financeTrackerBE.entity.User;
import com.diepau1312.financeTrackerBE.entity.UserSubscription;
import com.diepau1312.financeTrackerBE.repository.FamilyMemberRepository;
import com.diepau1312.financeTrackerBE.repository.UserSubscriptionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Tính gói "hiệu lực" của một người:
 * - Gói của chính họ nếu còn hiệu lực (gói hết hạn → FREE)
 * - Hoặc PREMIUM nếu là thành viên gia đình mà chủ nhà đang có Premium hiệu lực.
 * Dùng khi phát JWT (đăng nhập / làm mới phiên) và trả hồ sơ người dùng.
 */
@Service
@RequiredArgsConstructor
public class PlanResolver {

  public static final String FREE = "FREE";
  public static final String PLUS = "PLUS";
  public static final String PREMIUM = "PREMIUM";

  private final UserSubscriptionRepository subscriptionRepository;
  private final FamilyMemberRepository familyMemberRepository;

  /** Gói của riêng người dùng (không tính gia đình). */
  @Transactional(readOnly = true)
  public String ownPlan(UUID userId) {
    return subscriptionRepository.findByUserId(userId)
        .filter(UserSubscription::isActive)
        .map(UserSubscription::getPlanId)
        .orElse(FREE);
  }

  @Transactional(readOnly = true)
  public String effectivePlan(User user) {
    String own = ownPlan(user.getId());
    if (PREMIUM.equals(own)) return own;
    return isCoveredByFamily(user.getId()) ? PREMIUM : own;
  }

  /** true nếu người này là THÀNH VIÊN (không phải chủ) của gia đình có chủ đang Premium. */
  @Transactional(readOnly = true)
  public boolean isCoveredByFamily(UUID userId) {
    return familyMemberRepository.findByUserId(userId)
        .map(m -> m.getFamily())
        .map(Family::getOwner)
        .filter(owner -> !owner.getId().equals(userId))
        .map(owner -> PREMIUM.equals(ownPlan(owner.getId())))
        .orElse(false);
  }
}
