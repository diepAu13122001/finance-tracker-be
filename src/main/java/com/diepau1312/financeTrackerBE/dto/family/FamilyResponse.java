package com.diepau1312.financeTrackerBE.dto.family;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Data
@Builder
public class FamilyResponse {
  private UUID id;
  private String name;
  /** Chỉ chủ nhà thấy mã mời */
  private String inviteCode;
  /** OWNER | MEMBER — vai trò của người đang xem */
  private String myRole;
  private int maxMembers;
  /** Chủ nhà còn Premium hiệu lực không (không → thành viên mất quyền Premium) */
  private boolean ownerPremiumActive;
  private List<Member> members;

  @Data
  @Builder
  public static class Member {
    private UUID userId;
    private String displayName;
    private String email;
    private String role;
    private LocalDateTime joinedAt;
    private boolean me;
  }
}
