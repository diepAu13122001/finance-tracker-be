package com.diepau1312.financeTrackerBE.repository;

import com.diepau1312.financeTrackerBE.entity.AiUsage;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiUsageRepository extends JpaRepository<AiUsage, AiUsage.Key> {
}
