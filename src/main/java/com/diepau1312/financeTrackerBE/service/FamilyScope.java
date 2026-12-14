package com.diepau1312.financeTrackerBE.service;

import com.diepau1312.financeTrackerBE.repository.FamilyMemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Phạm vi dữ liệu dùng chung trong gia đình (đồ dùng, nhóm, theo dõi giá).
 * Ví và giao dịch KHÔNG dùng lớp này — luôn riêng tư.
 */
@Service
@RequiredArgsConstructor
public class FamilyScope {

  private final FamilyMemberRepository familyMemberRepository;

  /** Id của chính user + mọi thành viên cùng gia đình (luôn chứa userId, không bao giờ rỗng). */
  @Transactional(readOnly = true)
  public List<UUID> userIds(UUID userId) {
    List<UUID> ids = familyMemberRepository.findFamilyUserIds(userId);
    if (ids.isEmpty()) return List.of(userId);
    if (!ids.contains(userId)) {
      ids = new java.util.ArrayList<>(ids);
      ids.add(userId);
    }
    return ids;
  }
}
