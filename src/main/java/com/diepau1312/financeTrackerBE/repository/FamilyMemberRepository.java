package com.diepau1312.financeTrackerBE.repository;

import com.diepau1312.financeTrackerBE.entity.FamilyMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FamilyMemberRepository extends JpaRepository<FamilyMember, UUID> {

  Optional<FamilyMember> findByUserId(UUID userId);

  List<FamilyMember> findByFamilyIdOrderByJoinedAtAsc(UUID familyId);

  long countByFamilyId(UUID familyId);

  /** Id mọi thành viên cùng gia đình với user (kể cả chính user). Rỗng nếu không thuộc gia đình nào. */
  @Query("""
      SELECT m2.user.id FROM FamilyMember m1, FamilyMember m2
      WHERE m1.user.id = :userId AND m2.family.id = m1.family.id
      """)
  List<UUID> findFamilyUserIds(@Param("userId") UUID userId);
}
