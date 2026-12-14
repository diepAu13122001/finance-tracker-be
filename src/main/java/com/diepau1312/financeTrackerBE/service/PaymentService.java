package com.diepau1312.financeTrackerBE.service;

import com.diepau1312.financeTrackerBE.dto.payment.PaymentLinkResponse;
import com.diepau1312.financeTrackerBE.entity.*;
import com.diepau1312.financeTrackerBE.exception.AuthException;
import com.diepau1312.financeTrackerBE.exception.ForbiddenException;
import com.diepau1312.financeTrackerBE.exception.NotFoundException;
import com.diepau1312.financeTrackerBE.repository.*;
import com.diepau1312.financeTrackerBE.security.SecurityUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.payos.PayOS;
import vn.payos.model.v2.paymentRequests.CreatePaymentLinkRequest;
import vn.payos.model.v2.paymentRequests.CreatePaymentLinkResponse;
import vn.payos.model.v2.paymentRequests.PaymentLinkItem;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentService {

  // Không có khóa payOS (chạy local) thì bean không tồn tại → dùng ObjectProvider
  private final ObjectProvider<PayOS> payOSProvider;
  private final UserRepository userRepository;
  private final PaymentHistoryRepository paymentRepository;
  private final SubscriptionPlanRepository planRepository;
  private final UserSubscriptionRepository subscriptionRepository;
  private final PlanResolver planResolver;

  @Value("${payos.return-url}")
  private String returnUrl;

  @Value("${payos.cancel-url}")
  private String cancelUrl;

  /** true = giả lập thanh toán khi chạy local: không gọi payOS, người dùng tự bấm xác nhận. */
  @Value("${payos.simulate:false}")
  private boolean simulate;

  /**
   * Tạo link thanh toán PayOS cho 1 plan cụ thể.
   * <p>
   * Flow:
   * 1. Tra giá plan từ subscription_plans
   * 2. Tạo record PaymentHistory với status PENDING
   * 3. Gọi PayOS API tạo payment link
   * 4. Lưu paymentLinkId vào DB để verify webhook
   * 5. Trả về checkoutUrl cho frontend redirect
   */
  @Transactional
  public PaymentLinkResponse createPaymentLink(String planId) {

    User user = userRepository.findByEmail(SecurityUtil.getCurrentUserEmail())
        .orElseThrow(() -> new NotFoundException("Không tìm thấy user"));

    SubscriptionPlan plan = planRepository.findById(planId)
        .orElseThrow(() -> new NotFoundException("Plan không hợp lệ"));

    if (plan.getPriceVnd() == null || plan.getPriceVnd() <= 0) {
      throw new AuthException("Plan miễn phí, không cần thanh toán");
    }

    Quote quote = quoteFor(user, plan);
    if (quote.alreadyOwned()) {
      throw new AuthException("Bạn đã sở hữu gói này (hoặc gói cao hơn) trọn đời.");
    }
    long amount = quote.priceVnd();

    long orderCode = System.currentTimeMillis();

    if (simulate) {
      return createSimulatedLink(user, plan, orderCode, amount, quote.purchaseType());
    }

    PayOS payOS = payOSProvider.getIfAvailable();
    if (payOS == null) {
      throw new IllegalStateException("Chưa cấu hình thanh toán payOS");
    }
    CreatePaymentLinkResponse response = null;

    try {
      String description = "FT-" + orderCode;

      PaymentLinkItem item = PaymentLinkItem.builder()
          .name(("Upgrade " + planId).substring(0, Math.min(("Upgrade " + planId).length(), 25)))
          .quantity(1)
          .price(amount)
          .build();

      CreatePaymentLinkRequest  paymentData = CreatePaymentLinkRequest.builder()
          .orderCode(orderCode)
          .amount(amount)
          .description(description)
          .item(item)
          .returnUrl(returnUrl + "?orderCode=" + orderCode)
          .cancelUrl(cancelUrl + "?orderCode=" + orderCode)
          .build();

      response = payOS.paymentRequests().create(paymentData);

      // Chỉ lưu DB khi PayOS trả về thành công và signature hợp lệ
      PaymentHistory payment = PaymentHistory.builder()
          .user(user)
          .planId(planId)
          .amountVnd(amount)
          .purchaseType(quote.purchaseType())
          .status("PENDING")
          .payosOrderId(String.valueOf(orderCode))
          .payosPaymentLinkId(response.getPaymentLinkId())
          .build();

      paymentRepository.save(payment);

      log.info("Created PayOS payment link successfully: orderCode={}, user={}", orderCode, user.getEmail());

      return PaymentLinkResponse.builder()
          .checkoutUrl(response.getCheckoutUrl())
          .qrCode(response.getQrCode())
          .orderCode(String.valueOf(orderCode))
          .build();

    } catch (Exception e) {
      log.error("PayOS create payment link failed: orderCode={}, user={}", orderCode, user.getEmail(), e);

      // ✅ Nếu PayOS đã tạo link nhưng verify thất bại → hủy link để tránh rác
      if (response != null) {
        cancelPayOSLinkSilently(payOS, orderCode);
      } else {
        // response null nghĩa là PayOS vẫn có thể đã tạo (exception xảy ra khi parse/verify)
        // Dùng orderCode để cancel phòng ngừa
        cancelPayOSLinkSilently(payOS, orderCode);
      }

      throw new RuntimeException("Không thể tạo link thanh toán: " + e.getMessage());
    }
  }

  /**
   * Hủy PayOS link không throw exception — chỉ log lỗi
   * Tránh làm mất error gốc khi đang xử lý catch
   */
  private void cancelPayOSLinkSilently(PayOS payOS, long orderCode) {
    try {
      payOS.paymentRequests().cancel(orderCode, "Auto-cancel do lỗi tạo link");
      log.warn("Auto-cancelled PayOS link: orderCode={}", orderCode);
    } catch (Exception cancelEx) {
      log.error("Failed to auto-cancel PayOS link: orderCode={}, reason={}", orderCode, cancelEx.getMessage());
    }
  }

  // ─── Giả lập thanh toán (chỉ khi payos.simulate = true) ────────────────────

  private PaymentLinkResponse createSimulatedLink(User user, SubscriptionPlan plan, long orderCode,
                                                  long amount, String purchaseType) {
    paymentRepository.save(PaymentHistory.builder()
        .user(user)
        .planId(plan.getId())
        .amountVnd(amount)
        .purchaseType(purchaseType)
        .status("PENDING")
        .payosOrderId(String.valueOf(orderCode))
        .build());
    log.info("Simulated payment link: orderCode={}, plan={}", orderCode, plan.getId());
    // Đường dẫn tương đối → frontend mở trang thanh toán giả của chính nó
    return PaymentLinkResponse.builder()
        .checkoutUrl("/payment/simulate?orderCode=" + orderCode + "&plan=" + plan.getId()
            + "&amount=" + amount)
        .orderCode(String.valueOf(orderCode))
        .build();
  }

  /** Người dùng bấm "Thanh toán thành công" trên trang giả lập. */
  @Transactional
  public void confirmSimulated(String orderCode) {
    requireOwnSimulatedPayment(orderCode);
    activateSubscription(orderCode);
  }

  /** Người dùng bấm "Hủy" trên trang giả lập. */
  @Transactional
  public void cancelSimulated(String orderCode) {
    requireOwnSimulatedPayment(orderCode);
    markPaymentFailed(orderCode, "CANCELLED");
  }

  private void requireOwnSimulatedPayment(String orderCode) {
    if (!simulate) {
      throw new NotFoundException("Không tìm thấy giao dịch");
    }
    PaymentHistory payment = paymentRepository.findByPayosOrderId(orderCode)
        .orElseThrow(() -> new NotFoundException("Không tìm thấy giao dịch"));
    if (!payment.getUser().getEmail().equals(SecurityUtil.getCurrentUserEmail())) {
      throw new ForbiddenException("Không có quyền với giao dịch này");
    }
  }

  /**
   * Kích hoạt subscription sau khi thanh toán thành công.
   * Gọi từ WebhookController khi PayOS confirm payment.
   * <p>
   * Idempotent: gọi nhiều lần với cùng orderCode chỉ activate 1 lần.
   */
  @Transactional
  public void activateSubscription(String orderCode) {
    PaymentHistory payment = paymentRepository.findByPayosOrderId(orderCode).orElseThrow(() -> new NotFoundException("Không tìm thấy giao dịch"));

    // Tránh activate 2 lần (PayOS có thể retry webhook)
    if ("PAID".equals(payment.getStatus())) {
      log.info("Payment {} đã active trước đó, skip", orderCode);
      return;
    }

    // Đánh dấu đã thanh toán
    payment.setStatus("PAID");
    payment.setPaidAt(LocalDateTime.now());

    // Lấy hoặc tạo subscription
    User user = payment.getUser();
    SubscriptionPlan newPlan = planRepository.findById(payment.getPlanId()).orElseThrow(() -> new NotFoundException("Plan không tồn tại"));

    UserSubscription sub = subscriptionRepository.findByUserId(user.getId()).orElseGet(() -> UserSubscription.builder().user(user).startedAt(LocalDateTime.now()).build());

    // Plan mới = upgrade hiện tại
    sub.setPlan(newPlan);
    sub.setStatus("ACTIVE");
    sub.setPaymentRef(payment.getPayosOrderId());

    if (isLifetime(newPlan)) {
      // Gói trọn đời: không có ngày hết hạn
      sub.setExpiresAt(null);
    } else {
      // Gói tháng (cũ): còn hạn → cộng dồn 1 tháng, hết hạn → tính từ hôm nay
      LocalDateTime now = LocalDateTime.now();
      LocalDateTime baseDate = (sub.getExpiresAt() != null && sub.getExpiresAt().isAfter(now)) ? sub.getExpiresAt() : now;
      sub.setExpiresAt(baseDate.plusMonths(1));
    }

    subscriptionRepository.save(sub);
    log.info("Activated {} for user {} until {}", newPlan.getId(), user.getEmail(), sub.getExpiresAt());
  }

  // ─── Báo giá: mua mới hay nâng cấp ───────────────────────────────────────────

  /**
   * Giá phải trả cho 1 gói, theo tình trạng hiện tại của người dùng.
   * - Đã có Plus trọn đời → Premium chỉ trả chênh lệch (799k − 399k = 400k)
   * - Đã sở hữu gói đó (hoặc gói cao hơn) trọn đời → alreadyOwned
   */
  public record Quote(String planId, long priceVnd, long fullPriceVnd, String purchaseType,
                      boolean alreadyOwned, String billingCycle) {
  }

  @Transactional(readOnly = true)
  public java.util.List<Quote> quotes() {
    User user = userRepository.findByEmail(SecurityUtil.getCurrentUserEmail())
        .orElseThrow(() -> new NotFoundException("Không tìm thấy user"));
    return planRepository.findAll().stream()
        .filter(p -> p.getPriceVnd() != null && p.getPriceVnd() > 0)
        .sorted(java.util.Comparator.comparing(SubscriptionPlan::getPriceVnd))
        .map(p -> quoteFor(user, p))
        .toList();
  }

  Quote quoteFor(User user, SubscriptionPlan plan) {
    long full = plan.getPriceVnd();
    UserSubscription sub = subscriptionRepository.findByUserId(user.getId()).orElse(null);
    String own = planResolver.ownPlan(user.getId());
    boolean ownLifetime = sub != null && sub.isActive() && sub.getExpiresAt() == null && !"FREE".equals(own);

    if (ownLifetime && level(own) >= level(plan.getId())) {
      return new Quote(plan.getId(), 0, full, "OWNED", true, plan.getBillingCycle());
    }
    if (ownLifetime && "PLUS".equals(own) && "PREMIUM".equals(plan.getId())) {
      long plusPrice = planRepository.findById("PLUS").map(SubscriptionPlan::getPriceVnd).orElse(0L);
      long upgrade = Math.max(full - plusPrice, 1000);
      return new Quote(plan.getId(), upgrade, full, "UPGRADE", false, plan.getBillingCycle());
    }
    return new Quote(plan.getId(), full, full, "NEW", false, plan.getBillingCycle());
  }

  private static int level(String planId) {
    return switch (planId) {
      case "PREMIUM" -> 3;
      case "PLUS" -> 2;
      default -> 1;
    };
  }

  private static boolean isLifetime(SubscriptionPlan plan) {
    return "LIFETIME".equalsIgnoreCase(plan.getBillingCycle());
  }

  /**
   * Đánh dấu payment thất bại/hủy.
   */
  @Transactional
  public void markPaymentFailed(String orderCode, String reason) {
    paymentRepository.findByPayosOrderId(orderCode).ifPresent(p -> {
      if (!"PAID".equals(p.getStatus())) {  // không override nếu đã PAID
        p.setStatus("CANCELLED".equals(reason) ? "CANCELLED" : "FAILED");
        paymentRepository.save(p);
        log.info("Payment {} marked as {}", orderCode, p.getStatus());
      }
    });
  }
}