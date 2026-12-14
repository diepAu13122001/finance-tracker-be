package com.diepau1312.financeTrackerBE.repository;

import com.diepau1312.financeTrackerBE.entity.OAuthLoginTicket;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;

public interface OAuthLoginTicketRepository extends JpaRepository<OAuthLoginTicket, String> {

  @Modifying
  @Query("DELETE FROM OAuthLoginTicket t WHERE t.expiresAt < :now")
  int deleteExpired(@Param("now") LocalDateTime now);
}
