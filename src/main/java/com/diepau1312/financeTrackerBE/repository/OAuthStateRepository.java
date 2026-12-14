package com.diepau1312.financeTrackerBE.repository;

import com.diepau1312.financeTrackerBE.entity.OAuthState;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;

public interface OAuthStateRepository extends JpaRepository<OAuthState, String> {

  @Modifying
  @Query("DELETE FROM OAuthState s WHERE s.expiresAt < :now")
  int deleteExpired(@Param("now") LocalDateTime now);
}
