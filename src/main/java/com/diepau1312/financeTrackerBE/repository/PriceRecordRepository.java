package com.diepau1312.financeTrackerBE.repository;

import com.diepau1312.financeTrackerBE.entity.PriceRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PriceRecordRepository extends JpaRepository<PriceRecord, UUID> {

  List<PriceRecord> findByWatchIdOrderByObservedAtDescCreatedAtDesc(UUID watchId);

  List<PriceRecord> findByWatchIdInOrderByObservedAtDescCreatedAtDesc(Collection<UUID> watchIds);

  Optional<PriceRecord> findByIdAndUserIdIn(UUID id, Collection<UUID> userIds);
}
