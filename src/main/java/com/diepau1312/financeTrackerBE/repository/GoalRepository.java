package com.diepau1312.financeTrackerBE.repository;

import com.diepau1312.financeTrackerBE.entity.Goal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GoalRepository extends JpaRepository<Goal, UUID> {

  @Query("SELECT g FROM Goal g JOIN FETCH g.category WHERE g.user.id = :userId ORDER BY g.sortOrder ASC, g.createdAt ASC")
  List<Goal> findAllByUserId(@Param("userId") UUID userId);

  Optional<Goal> findByIdAndUserId(UUID id, UUID userId);

  long countByUserId(UUID userId);

  long countByUserIdAndPinnedTrue(UUID userId);

  /**
   * Tổng tiền giao dịch của 1 danh mục (và các danh mục con trực tiếp) từ ngày bắt đầu.
   * LEFT JOIN parent để giao dịch thuộc danh mục gốc (parent = null) vẫn được tính.
   */
  @Query("""
      SELECT COALESCE(SUM(t.amount), 0) FROM Transaction t
      JOIN t.category c
      LEFT JOIN c.parent p
      WHERE t.user.id = :userId
        AND (c.id = :categoryId OR p.id = :categoryId)
        AND t.transactionDate >= :startDate
        AND t.transactionDate <= :endDate
      """)
  Long sumCategoryAmount(@Param("userId") UUID userId,
                         @Param("categoryId") UUID categoryId,
                         @Param("startDate") LocalDate startDate,
                         @Param("endDate") LocalDate endDate);
}
