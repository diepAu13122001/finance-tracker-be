package com.diepau1312.financeTrackerBE.repository;

import com.diepau1312.financeTrackerBE.entity.Family;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface FamilyRepository extends JpaRepository<Family, UUID> {
  Optional<Family> findByOwnerId(UUID ownerId);

  Optional<Family> findByInviteCode(String inviteCode);

  boolean existsByInviteCode(String inviteCode);
}
