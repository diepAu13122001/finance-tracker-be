package com.diepau1312.financeTrackerBE.repository;

import com.diepau1312.financeTrackerBE.entity.PriceWatch;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PriceWatchRepository extends JpaRepository<PriceWatch, UUID> {

  List<PriceWatch> findByUserIdInOrderByUpdatedAtDesc(Collection<UUID> userIds);

  Optional<PriceWatch> findByIdAndUserIdIn(UUID id, Collection<UUID> userIds);
}
