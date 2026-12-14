package com.diepau1312.financeTrackerBE.service;

import com.diepau1312.financeTrackerBE.entity.Family;
import com.diepau1312.financeTrackerBE.entity.FamilyMember;
import com.diepau1312.financeTrackerBE.entity.User;
import com.diepau1312.financeTrackerBE.exception.AuthException;
import com.diepau1312.financeTrackerBE.exception.NotFoundException;
import com.diepau1312.financeTrackerBE.exception.PlanUpgradeRequiredException;
import com.diepau1312.financeTrackerBE.repository.FamilyMemberRepository;
import com.diepau1312.financeTrackerBE.repository.FamilyRepository;
import com.diepau1312.financeTrackerBE.repository.UserRepository;
import com.diepau1312.financeTrackerBE.security.SecurityUtil;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DisplayName("FamilyService — tài khoản gia đình")
class FamilyServiceTest {

  private final FamilyRepository familyRepo = mock(FamilyRepository.class);
  private final FamilyMemberRepository memberRepo = mock(FamilyMemberRepository.class);
  private final UserRepository userRepo = mock(UserRepository.class);
  private final PlanResolver planResolver = mock(PlanResolver.class);
  private final NotificationService notif = mock(NotificationService.class);
  private final FamilyService service = new FamilyService(familyRepo, memberRepo, userRepo, planResolver, notif);

  private MockedStatic<SecurityUtil> security;
  private final User me = User.builder().id(UUID.randomUUID()).email("me@x.vn").firstName("Minh").build();
  private final User owner = User.builder().id(UUID.randomUUID()).email("owner@x.vn").firstName("Lan").build();

  @BeforeEach
  void setUp() {
    security = mockStatic(SecurityUtil.class);
    security.when(SecurityUtil::getCurrentUserEmail).thenReturn("me@x.vn");
    when(userRepo.findByEmail("me@x.vn")).thenReturn(Optional.of(me));
    when(familyRepo.save(any())).thenAnswer(inv -> {
      Family f = inv.getArgument(0);
      if (f.getId() == null) f.setId(UUID.randomUUID());
      return f;
    });
  }

  @AfterEach
  void tearDown() {
    security.close();
  }

  @Test
  @DisplayName("Tạo gia đình cần Premium tự mua")
  void createRequiresOwnPremium() {
    when(planResolver.ownPlan(me.getId())).thenReturn("PLUS");
    assertThatThrownBy(() -> service.create("Nhà mình")).isInstanceOf(PlanUpgradeRequiredException.class);
  }

  @Test
  @DisplayName("Tạo gia đình → mã mời 10 ký tự, chủ là thành viên OWNER")
  void createFamily() {
    when(planResolver.ownPlan(me.getId())).thenReturn("PREMIUM");
    when(memberRepo.findByUserId(me.getId())).thenReturn(Optional.empty());

    var res = service.create("Nhà mình");

    assertThat(res.getInviteCode()).hasSize(10).matches("[A-Z2-9]+");
    assertThat(res.getMyRole()).isEqualTo("OWNER");
    ArgumentCaptor<FamilyMember> m = ArgumentCaptor.forClass(FamilyMember.class);
    verify(memberRepo).save(m.capture());
    assertThat(m.getValue().getRole()).isEqualTo(FamilyMember.Role.OWNER);
  }

  private Family ownersFamily() {
    return Family.builder().id(UUID.randomUUID()).owner(owner).name("Nhà Lan").inviteCode("ABCDEFGH23").build();
  }

  @Test
  @DisplayName("Tham gia bằng mã (không phân biệt hoa thường) → báo cho chủ nhà")
  void joinWithCode() {
    Family f = ownersFamily();
    when(memberRepo.findByUserId(me.getId())).thenReturn(Optional.empty());
    when(familyRepo.findByInviteCode("ABCDEFGH23")).thenReturn(Optional.of(f));
    when(planResolver.ownPlan(owner.getId())).thenReturn("PREMIUM");
    when(memberRepo.countByFamilyId(f.getId())).thenReturn(2L);

    var res = service.join(" abcd-efgh23 ");

    assertThat(res.getMyRole()).isEqualTo("MEMBER");
    assertThat(res.getInviteCode()).isNull(); // thành viên không thấy mã mời
    verify(notif).notify(eq(owner), eq("FAMILY"), any(), contains("Minh"), eq(f.getId()), eq("/family"), isNull());
  }

  @Test
  @DisplayName("Gia đình đủ 5 người → từ chối")
  void joinFull() {
    Family f = ownersFamily();
    when(memberRepo.findByUserId(me.getId())).thenReturn(Optional.empty());
    when(familyRepo.findByInviteCode("ABCDEFGH23")).thenReturn(Optional.of(f));
    when(planResolver.ownPlan(owner.getId())).thenReturn("PREMIUM");
    when(memberRepo.countByFamilyId(f.getId())).thenReturn(5L);

    assertThatThrownBy(() -> service.join("ABCDEFGH23")).isInstanceOf(AuthException.class).hasMessageContaining("5");
    verify(memberRepo, never()).save(any());
  }

  @Test
  @DisplayName("Chủ nhà hết Premium → không cho tham gia")
  void joinOwnerNotPremium() {
    Family f = ownersFamily();
    when(memberRepo.findByUserId(me.getId())).thenReturn(Optional.empty());
    when(familyRepo.findByInviteCode("ABCDEFGH23")).thenReturn(Optional.of(f));
    when(planResolver.ownPlan(owner.getId())).thenReturn("FREE");

    assertThatThrownBy(() -> service.join("ABCDEFGH23")).isInstanceOf(AuthException.class);
  }

  @Test
  @DisplayName("Mã sai → NotFound")
  void joinWrongCode() {
    when(memberRepo.findByUserId(me.getId())).thenReturn(Optional.empty());
    when(familyRepo.findByInviteCode(any())).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.join("ZZZZZZZZZZ")).isInstanceOf(NotFoundException.class);
  }

  @Test
  @DisplayName("Chủ nhà không thể 'rời', phải giải tán")
  void ownerCannotLeave() {
    Family f = Family.builder().id(UUID.randomUUID()).owner(me).name("Nhà").inviteCode("X").build();
    when(memberRepo.findByUserId(me.getId())).thenReturn(Optional.of(
        FamilyMember.builder().family(f).user(me).role(FamilyMember.Role.OWNER).build()));
    assertThatThrownBy(service::leave).isInstanceOf(AuthException.class);
  }

  @Test
  @DisplayName("Chủ nhà xóa thành viên → thành viên được báo")
  void ownerRemovesMember() {
    Family f = Family.builder().id(UUID.randomUUID()).owner(me).name("Nhà").inviteCode("X").build();
    User other = User.builder().id(UUID.randomUUID()).email("o@x.vn").build();
    FamilyMember m = FamilyMember.builder().family(f).user(other).role(FamilyMember.Role.MEMBER).build();
    when(familyRepo.findByOwnerId(me.getId())).thenReturn(Optional.of(f));
    when(memberRepo.findByUserId(other.getId())).thenReturn(Optional.of(m));
    when(memberRepo.findByFamilyIdOrderByJoinedAtAsc(f.getId())).thenReturn(List.of());

    service.removeMember(other.getId());

    verify(memberRepo).delete(m);
    verify(notif).notify(eq(other), eq("FAMILY"), any(), any(), any(), any(), isNull());
  }
}
