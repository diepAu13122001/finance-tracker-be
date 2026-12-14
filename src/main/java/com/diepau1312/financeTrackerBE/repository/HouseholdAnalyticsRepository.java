package com.diepau1312.financeTrackerBE.repository;

import com.diepau1312.financeTrackerBE.dto.household.HouseholdAnalyticsDTO;
import com.diepau1312.financeTrackerBE.entity.HouseholdItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Repository
public interface HouseholdAnalyticsRepository extends JpaRepository<HouseholdItem, UUID> {

  /**
   * Tổng hợp chi tiêu theo THÁNG và theo NHÓM đồ dùng (nhóm do người dùng tự tạo).
   * <p>
   * LEFT JOIN để món chưa phân nhóm vẫn được tính (groupId = null).
   * to_char(date, 'YYYY-MM') gom các ngày cùng tháng; phải bọc CAST(... AS String)
   * vì Hibernate 6 không biết kiểu trả về của to_char.
   */
  @Query("""
          SELECT new com.diepau1312.financeTrackerBE.dto.household.HouseholdAnalyticsDTO(
              CAST(FUNCTION('to_char', h.purchaseDate, 'YYYY-MM') AS String),
              g.id,
              g.name,
              g.color,
              SUM(h.price),
              COUNT(h)
          )
          FROM HouseholdItem h
          LEFT JOIN h.group g
          WHERE h.user.id IN :userIds
            AND h.purchaseDate >= :fromDate
            AND h.price IS NOT NULL
          GROUP BY CAST(FUNCTION('to_char', h.purchaseDate, 'YYYY-MM') AS String), g.id, g.name, g.color
          ORDER BY CAST(FUNCTION('to_char', h.purchaseDate, 'YYYY-MM') AS String) ASC
      """)
  List<HouseholdAnalyticsDTO> findSpendingByMonthAndGroup(
      @Param("userIds") java.util.Collection<UUID> userIds,
      @Param("fromDate") LocalDate fromDate);

  /**
   * Tổng chi tiêu đồ dùng trong khoảng [from, to) — dùng để so sánh tháng này vs tháng trước.
   * COALESCE(SUM, 0): nếu không có item nào thì trả 0 thay vì null.
   */
  @Query("""
          SELECT COALESCE(SUM(h.price), 0)
          FROM HouseholdItem h
          WHERE h.user.id IN :userIds
            AND h.purchaseDate >= :from
            AND h.purchaseDate < :to
            AND h.price IS NOT NULL
      """)
  Long sumSpendingBetween(
      @Param("userIds") java.util.Collection<UUID> userIds,
      @Param("from") LocalDate from,
      @Param("to") LocalDate to);
}