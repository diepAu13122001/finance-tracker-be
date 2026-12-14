package com.diepau1312.financeTrackerBE.service;

import com.diepau1312.financeTrackerBE.dto.family.FamilyResponse;
import com.diepau1312.financeTrackerBE.entity.Family;
import com.diepau1312.financeTrackerBE.entity.FamilyMember;
import com.diepau1312.financeTrackerBE.entity.FamilyMember.Role;
import com.diepau1312.financeTrackerBE.entity.User;
import com.diepau1312.financeTrackerBE.exception.AuthException;
import com.diepau1312.financeTrackerBE.exception.ForbiddenException;
import com.diepau1312.financeTrackerBE.exception.NotFoundException;
import com.diepau1312.financeTrackerBE.exception.PlanUpgradeRequiredException;
import com.diepau1312.financeTrackerBE.repository.FamilyMemberRepository;
import com.diepau1312.financeTrackerBE.repository.FamilyRepository;
import com.diepau1312.financeTrackerBE.repository.UserRepository;
import com.diepau1312.financeTrackerBE.security.SecurityUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Tài khoản gia đình (Premium): chủ gói Premium + tối đa 4 thành viên.
 * - Thành viên nhận quyền Premium trên tài khoản riêng (xem PlanResolver).
 * - Ví/giao dịch vẫn riêng tư; đồ dùng, nhóm đồ, theo dõi giá dùng chung (FamilyScope).
 * - Tham gia bằng mã mời 10 ký tự (bỏ các ký tự dễ nhầm 0/O, 1/I).
 */
@Service
@RequiredArgsConstructor
public class FamilyService {

  public static final int MAX_MEMBERS = 5; // gồm cả chủ nhà
  private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
  private static final int CODE_LENGTH = 10;
  private static final SecureRandom RANDOM = new SecureRandom();

  private final FamilyRepository familyRepository;
  private final FamilyMemberRepository memberRepository;
  private final UserRepository userRepository;
  private final PlanResolver planResolver;
  private final NotificationService notificationService;

  private User currentUser() {
    return userRepository.findByEmail(SecurityUtil.getCurrentUserEmail())
        .orElseThrow(() -> new NotFoundException("Không tìm thấy user"));
  }

  /** Gia đình của tôi; Optional.empty() nếu chưa tham gia. */
  @Transactional(readOnly = true)
  public Optional<FamilyResponse> getMyFamily() {
    User me = currentUser();
    return memberRepository.findByUserId(me.getId()).map(m -> toResponse(m.getFamily(), me));
  }

  @Transactional
  public FamilyResponse create(String name) {
    User me = currentUser();
    // Chỉ người TỰ MUA Premium được lập gia đình (thành viên được tặng Premium thì không)
    if (!PlanResolver.PREMIUM.equals(planResolver.ownPlan(me.getId()))) {
      throw new PlanUpgradeRequiredException("PREMIUM", null);
    }
    if (memberRepository.findByUserId(me.getId()).isPresent()) {
      throw new AuthException("Bạn đã ở trong một gia đình. Rời gia đình hiện tại trước khi tạo mới.");
    }
    Family family = familyRepository.save(Family.builder()
        .owner(me).name(name.trim()).inviteCode(newInviteCode()).build());
    memberRepository.save(FamilyMember.builder().family(family).user(me).role(Role.OWNER).build());
    return toResponse(family, me);
  }

  @Transactional
  public FamilyResponse join(String rawCode) {
    User me = currentUser();
    if (memberRepository.findByUserId(me.getId()).isPresent()) {
      throw new AuthException("Bạn đã ở trong một gia đình. Rời gia đình hiện tại trước khi tham gia nơi khác.");
    }
    String code = rawCode.trim().toUpperCase().replace("-", "").replace(" ", "");
    Family family = familyRepository.findByInviteCode(code)
        .orElseThrow(() -> new NotFoundException("Mã mời không đúng hoặc đã được đổi"));
    if (!PlanResolver.PREMIUM.equals(planResolver.ownPlan(family.getOwner().getId()))) {
      throw new AuthException("Gói Premium của chủ gia đình đã hết hiệu lực, chưa thể tham gia.");
    }
    if (memberRepository.countByFamilyId(family.getId()) >= MAX_MEMBERS) {
      throw new AuthException("Gia đình đã đủ " + MAX_MEMBERS + " người.");
    }
    memberRepository.save(FamilyMember.builder().family(family).user(me).role(Role.MEMBER).build());

    notificationService.notify(family.getOwner(), "FAMILY",
        "Thành viên mới",
        displayName(me) + " đã tham gia " + family.getName() + ".",
        family.getId(), "/family", null);
    return toResponse(family, me);
  }

  @Transactional
  public FamilyResponse rename(String name) {
    User me = currentUser();
    Family family = ownedFamily(me);
    family.setName(name.trim());
    return toResponse(family, me);
  }

  @Transactional
  public FamilyResponse regenerateInviteCode() {
    User me = currentUser();
    Family family = ownedFamily(me);
    family.setInviteCode(newInviteCode());
    return toResponse(family, me);
  }

  @Transactional
  public FamilyResponse removeMember(UUID userId) {
    User me = currentUser();
    Family family = ownedFamily(me);
    if (userId.equals(me.getId())) {
      throw new AuthException("Chủ nhà không thể tự xóa mình. Hãy giải tán gia đình nếu muốn.");
    }
    FamilyMember member = memberRepository.findByUserId(userId)
        .filter(m -> m.getFamily().getId().equals(family.getId()))
        .orElseThrow(() -> new NotFoundException("Không tìm thấy thành viên"));
    memberRepository.delete(member);
    notificationService.notify(member.getUser(), "FAMILY",
        "Bạn đã rời gia đình",
        "Chủ nhà đã xóa bạn khỏi " + family.getName() + ". Dữ liệu của bạn vẫn được giữ nguyên.",
        family.getId(), "/pricing", null);
    return toResponse(family, me);
  }

  /** Thành viên tự rời gia đình. */
  @Transactional
  public void leave() {
    User me = currentUser();
    FamilyMember member = memberRepository.findByUserId(me.getId())
        .orElseThrow(() -> new NotFoundException("Bạn chưa ở trong gia đình nào"));
    if (member.getRole() == Role.OWNER) {
      throw new AuthException("Chủ nhà không thể rời. Hãy giải tán gia đình nếu muốn.");
    }
    Family family = member.getFamily();
    memberRepository.delete(member);
    notificationService.notify(family.getOwner(), "FAMILY",
        "Thành viên đã rời",
        displayName(me) + " đã rời " + family.getName() + ".",
        family.getId(), "/family", null);
  }

  /** Chủ nhà giải tán gia đình — mọi thành viên trở về gói của riêng họ. */
  @Transactional
  public void dissolve() {
    User me = currentUser();
    Family family = ownedFamily(me);
    List<FamilyMember> members = memberRepository.findByFamilyIdOrderByJoinedAtAsc(family.getId());
    for (FamilyMember m : members) {
      if (m.getRole() == Role.MEMBER) {
        notificationService.notify(m.getUser(), "FAMILY",
            "Gia đình đã giải tán",
            family.getName() + " đã được giải tán. Dữ liệu của bạn vẫn được giữ nguyên.",
            family.getId(), "/pricing", null);
      }
    }
    memberRepository.deleteAll(members);
    familyRepository.delete(family);
  }

  // ─── helpers ──────────────────────────────────────────────────────────────

  private Family ownedFamily(User me) {
    Family family = familyRepository.findByOwnerId(me.getId())
        .orElseThrow(() -> new NotFoundException("Bạn chưa tạo gia đình"));
    if (!family.getOwner().getId().equals(me.getId())) {
      throw new ForbiddenException("Chỉ chủ nhà mới làm được thao tác này");
    }
    return family;
  }

  private String newInviteCode() {
    for (int attempt = 0; attempt < 10; attempt++) {
      StringBuilder sb = new StringBuilder(CODE_LENGTH);
      for (int i = 0; i < CODE_LENGTH; i++) {
        sb.append(CODE_ALPHABET.charAt(RANDOM.nextInt(CODE_ALPHABET.length())));
      }
      String code = sb.toString();
      if (!familyRepository.existsByInviteCode(code)) return code;
    }
    throw new IllegalStateException("Không tạo được mã mời");
  }

  static String displayName(User u) {
    String first = u.getFirstName() == null ? "" : u.getFirstName().trim();
    String last = u.getLastName() == null ? "" : u.getLastName().trim();
    String full = (first + " " + last).trim();
    return full.isEmpty() ? u.getEmail() : full;
  }

  private FamilyResponse toResponse(Family family, User me) {
    boolean isOwner = family.getOwner().getId().equals(me.getId());
    List<FamilyResponse.Member> members = memberRepository.findByFamilyIdOrderByJoinedAtAsc(family.getId())
        .stream()
        .map(m -> FamilyResponse.Member.builder()
            .userId(m.getUser().getId())
            .displayName(displayName(m.getUser()))
            .email(m.getUser().getEmail())
            .role(m.getRole().name())
            .joinedAt(m.getJoinedAt())
            .me(m.getUser().getId().equals(me.getId()))
            .build())
        .toList();
    return FamilyResponse.builder()
        .id(family.getId())
        .name(family.getName())
        .inviteCode(isOwner ? family.getInviteCode() : null)
        .myRole(isOwner ? "OWNER" : "MEMBER")
        .maxMembers(MAX_MEMBERS)
        .ownerPremiumActive(PlanResolver.PREMIUM.equals(planResolver.ownPlan(family.getOwner().getId())))
        .members(members)
        .build();
  }
}
