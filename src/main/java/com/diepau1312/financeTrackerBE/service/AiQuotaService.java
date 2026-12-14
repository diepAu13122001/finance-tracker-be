package com.diepau1312.financeTrackerBE.service;

import com.diepau1312.financeTrackerBE.entity.AiUsage;
import com.diepau1312.financeTrackerBE.exception.NotFoundException;
import com.diepau1312.financeTrackerBE.exception.QuotaExceededException;
import com.diepau1312.financeTrackerBE.repository.AiUsageRepository;
import com.diepau1312.financeTrackerBE.repository.UserRepository;
import com.diepau1312.financeTrackerBE.security.SecurityUtil;
import com.diepau1312.financeTrackerBE.util.VnTime;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Hạn mức AI theo tháng (fair use) — cần thiết vì gói bán trọn đời nhưng chi phí gọi
 * Gemini phát sinh mỗi tháng. Xem planer/AI_COST_ANALYSIS.md để biết cách tính.
 * FREE 0 · PLUS 30 · PREMIUM 300 lượt/người/tháng. Một ảnh = một lượt.
 */
@Service
@RequiredArgsConstructor
public class AiQuotaService {

  public static final Map<String, Integer> MONTHLY_LIMITS = Map.of(
      "FREE", 0,
      "PLUS", 30,
      "PREMIUM", 300);

  private static final DateTimeFormatter PERIOD = DateTimeFormatter.ofPattern("yyyy-MM");

  private final AiUsageRepository usageRepository;
  private final UserRepository userRepository;

  private UUID currentUserId() {
    return userRepository.findByEmail(SecurityUtil.getCurrentUserEmail())
        .orElseThrow(() -> new NotFoundException("Không tìm thấy user")).getId();
  }

  static String currentPeriod() {
    return VnTime.today().format(PERIOD);
  }

  /** Trừ {@code units} lượt; hết lượt → 429 kèm thông báo tiếng Việt. */
  @Transactional
  public void consume(int units) {
    UUID userId = currentUserId();
    int limit = MONTHLY_LIMITS.getOrDefault(currentPlan(), 0);
    String period = currentPeriod();
    AiUsage usage = usageRepository.findById(new AiUsage.Key(userId, period))
        .orElseGet(() -> AiUsage.builder().userId(userId).period(period).requestCount(0).build());
    if (usage.getRequestCount() + units > limit) {
      int left = Math.max(0, limit - usage.getRequestCount());
      throw new QuotaExceededException(left == 0
          ? "Bạn đã dùng hết " + limit + " lượt AI của tháng này. Lượt mới được cộng vào ngày 1 tháng sau."
          : "Chỉ còn " + left + " lượt AI trong tháng này, hãy bớt số ảnh.");
    }
    usage.setRequestCount(usage.getRequestCount() + units);
    usageRepository.save(usage);
  }

  /** Trả lại lượt khi AI lỗi (không phải lỗi của người dùng). */
  @Transactional
  public void refund(int units) {
    UUID userId = currentUserId();
    usageRepository.findById(new AiUsage.Key(userId, currentPeriod())).ifPresent(u -> {
      u.setRequestCount(Math.max(0, u.getRequestCount() - units));
      usageRepository.save(u);
    });
  }

  @Transactional(readOnly = true)
  public Map<String, Object> usage() {
    UUID userId = currentUserId();
    String period = currentPeriod();
    int used = usageRepository.findById(new AiUsage.Key(userId, period))
        .map(AiUsage::getRequestCount).orElse(0);
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("period", period);
    m.put("used", used);
    m.put("limit", MONTHLY_LIMITS.getOrDefault(currentPlan(), 0));
    return m;
  }

  /** Gói hiệu lực trong JWT (đã tính gia đình) */
  private static String currentPlan() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth == null) return "FREE";
    return auth.getAuthorities().stream().map(GrantedAuthority::getAuthority)
        .filter(a -> a.startsWith("PLAN_")).map(a -> a.substring(5)).findFirst().orElse("FREE");
  }
}
