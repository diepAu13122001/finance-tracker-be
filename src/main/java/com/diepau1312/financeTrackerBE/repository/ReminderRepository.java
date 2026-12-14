package com.diepau1312.financeTrackerBE.repository;

import com.diepau1312.financeTrackerBE.entity.Reminder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReminderRepository extends JpaRepository<Reminder, UUID> {

  /** Nhắc việc của tôi + nhắc việc được chia sẻ bởi người trong gia đình. */
  @Query("""
      SELECT r FROM Reminder r
      WHERE r.user.id = :userId OR (r.shared = true AND r.user.id IN :familyIds)
      ORDER BY r.active DESC, r.dueDate ASC
      """)
  List<Reminder> findVisible(@Param("userId") UUID userId, @Param("familyIds") Collection<UUID> familyIds);

  long countByUserIdAndActiveTrue(UUID userId);

  Optional<Reminder> findByIdAndUserId(UUID id, UUID userId);

  /** Nhắc việc đang bật, tới hạn nhắc (due_date - 30 ngày ≤ hôm nay) — scheduler lọc tiếp theo remind_before_days. */
  @Query("SELECT r FROM Reminder r JOIN FETCH r.user WHERE r.active = true AND r.dueDate <= :cutoff")
  List<Reminder> findActiveDueBefore(@Param("cutoff") LocalDate cutoff);
}
