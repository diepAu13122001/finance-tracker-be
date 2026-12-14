package com.diepau1312.financeTrackerBE.repository;

import com.diepau1312.financeTrackerBE.entity.HouseholdGroup;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HouseholdGroupRepository extends JpaRepository<HouseholdGroup, UUID> {

  List<HouseholdGroup> findByUserIdInOrderBySortOrderAscNameAsc(Collection<UUID> userIds);

  Optional<HouseholdGroup> findByIdAndUserIdIn(UUID id, Collection<UUID> userIds);

  long countByUserIdIn(Collection<UUID> userIds);
}
