package com.diepau1312.financeTrackerBE.service;

import com.diepau1312.financeTrackerBE.entity.*;
import com.diepau1312.financeTrackerBE.repository.FamilyMemberRepository;
import com.diepau1312.financeTrackerBE.repository.UserSubscriptionRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@DisplayName("PlanResolver — gói hiệu lực (tự mua / nhờ gia đình)")
class PlanResolverTest {

  private final UserSubscriptionRepository subs = mock(UserSubscriptionRepository.class);
  private final FamilyMemberRepository members = mock(FamilyMemberRepository.class);
  private final PlanResolver resolver = new PlanResolver(subs, members);

  private final User owner = User.builder().id(UUID.randomUUID()).email("owner@x.vn").build();
  private final User member = User.builder().id(UUID.randomUUID()).email("member@x.vn").build();

  private UserSubscription sub(User u, String plan, LocalDateTime expires) {
    return UserSubscription.builder().user(u).status("ACTIVE")
        .plan(SubscriptionPlan.builder().id(plan).build()).expiresAt(expires).build();
  }

  @Test
  @DisplayName("Gói tháng cũ đã hết hạn → FREE (trước đây vẫn được giữ gói cũ)")
  void expiredOwnPlanIsFree() {
    when(subs.findByUserId(member.getId())).thenReturn(Optional.of(sub(member, "PLUS", LocalDateTime.now().minusDays(1))));
    assertThat(resolver.effectivePlan(member)).isEqualTo("FREE");
  }

  @Test
  @DisplayName("Thành viên gia đình có chủ Premium trọn đời → PREMIUM")
  void familyMemberGetsPremium() {
    Family family = Family.builder().id(UUID.randomUUID()).owner(owner).build();
    when(subs.findByUserId(member.getId())).thenReturn(Optional.of(sub(member, "FREE", null)));
    when(subs.findByUserId(owner.getId())).thenReturn(Optional.of(sub(owner, "PREMIUM", null)));
    when(members.findByUserId(member.getId())).thenReturn(Optional.of(
        FamilyMember.builder().family(family).user(member).role(FamilyMember.Role.MEMBER).build()));

    assertThat(resolver.effectivePlan(member)).isEqualTo("PREMIUM");
    assertThat(resolver.ownPlan(member.getId())).isEqualTo("FREE");
  }

  @Test
  @DisplayName("Chủ nhà mất Premium → thành viên về gói của mình")
  void ownerLostPremium() {
    Family family = Family.builder().id(UUID.randomUUID()).owner(owner).build();
    when(subs.findByUserId(member.getId())).thenReturn(Optional.of(sub(member, "PLUS", null)));
    when(subs.findByUserId(owner.getId())).thenReturn(Optional.of(sub(owner, "PREMIUM", LocalDateTime.now().minusDays(2))));
    when(members.findByUserId(member.getId())).thenReturn(Optional.of(
        FamilyMember.builder().family(family).user(member).role(FamilyMember.Role.MEMBER).build()));

    assertThat(resolver.effectivePlan(member)).isEqualTo("PLUS");
  }
}
