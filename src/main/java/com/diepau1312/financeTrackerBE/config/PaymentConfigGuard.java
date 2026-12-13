package com.diepau1312.financeTrackerBE.config;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Chặn khởi động backend ở profile prod nếu cấu hình thanh toán không an toàn:
 * <ul>
 *   <li>PAYMENT_SIMULATE=true → người dùng tự "xác nhận" thanh toán và lên gói trả phí miễn phí.</li>
 *   <li>Đã cấu hình payOS nhưng PAYOS_RETURN_URL / PAYOS_CANCEL_URL vẫn trỏ về localhost
 *       → khách bị chuyển về máy của chính họ sau khi thanh toán.</li>
 * </ul>
 * Giả lập thanh toán chỉ dùng được khi KHÔNG bật profile prod (vd. local, hoặc chạy Docker
 * với SPRING_PROFILES_ACTIVE=dev để test).
 */
@Component
public class PaymentConfigGuard {

  private final Environment environment;

  @Value("${payos.simulate:false}")
  private boolean simulate;

  @Value("${payos.client-id:}")
  private String clientId;

  @Value("${payos.api-key:}")
  private String apiKey;

  @Value("${payos.checksum-key:}")
  private String checksumKey;

  @Value("${payos.return-url:}")
  private String returnUrl;

  @Value("${payos.cancel-url:}")
  private String cancelUrl;

  public PaymentConfigGuard(Environment environment) {
    this.environment = environment;
  }

  @PostConstruct
  void validate() {
    boolean prod = environment.acceptsProfiles(Profiles.of("prod"));
    boolean payOsConfigured = !isBlank(clientId) && !isBlank(apiKey) && !isBlank(checksumKey);
    List<String> problems = findProblems(prod, simulate, payOsConfigured, returnUrl, cancelUrl);
    if (!problems.isEmpty()) {
      throw new IllegalStateException("Cấu hình thanh toán không hợp lệ cho production: "
          + String.join("; ", problems));
    }
  }

  /** Tách riêng (public static) để test không cần Spring context. */
  public static List<String> findProblems(boolean prod, boolean simulate, boolean payOsConfigured,
                                   String returnUrl, String cancelUrl) {
    List<String> problems = new ArrayList<>();
    if (!prod) {
      return problems;
    }
    if (simulate) {
      problems.add("PAYMENT_SIMULATE phải là false khi chạy profile prod");
    }
    if (payOsConfigured) {
      if (isLocalUrl(returnUrl)) {
        problems.add("PAYOS_RETURN_URL phải là domain frontend thật, không phải localhost");
      }
      if (isLocalUrl(cancelUrl)) {
        problems.add("PAYOS_CANCEL_URL phải là domain frontend thật, không phải localhost");
      }
    }
    return problems;
  }

  public static boolean isLocalUrl(String url) {
    if (isBlank(url)) {
      return true;
    }
    String u = url.toLowerCase(Locale.ROOT);
    return u.contains("://localhost") || u.contains("://127.0.0.1") || u.contains("://[::1]")
        || u.contains("://0.0.0.0");
  }

  private static boolean isBlank(String s) {
    return s == null || s.isBlank();
  }
}
