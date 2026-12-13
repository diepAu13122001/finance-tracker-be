package com.diepau1312.financeTrackerBE.service;

import com.diepau1312.financeTrackerBE.dto.payment.PaymentLinkResponse;
import com.diepau1312.financeTrackerBE.entity.PaymentHistory;
import com.diepau1312.financeTrackerBE.entity.SubscriptionPlan;
import com.diepau1312.financeTrackerBE.entity.User;
import com.diepau1312.financeTrackerBE.entity.UserSubscription;
import com.diepau1312.financeTrackerBE.exception.ForbiddenException;
import com.diepau1312.financeTrackerBE.exception.NotFoundException;
import com.diepau1312.financeTrackerBE.repository.PaymentHistoryRepository;
import com.diepau1312.financeTrackerBE.repository.SubscriptionPlanRepository;
import com.diepau1312.financeTrackerBE.repository.UserRepository;
import com.diepau1312.financeTrackerBE.repository.UserSubscriptionRepository;
import com.diepau1312.financeTrackerBE.security.SecurityUtil;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;
import vn.payos.PayOS;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DisplayName("PaymentService — giả lập thanh toán khi chạy local")
class PaymentSimulationTest {

  private final UserRepository userRepository = mock(UserRepository.class);
  private final PaymentHistoryRepository paymentRepository = mock(PaymentHistoryRepository.class);
  private final SubscriptionPlanRepository planRepository = mock(SubscriptionPlanRepository.class);
  private final UserSubscriptionRepository subscriptionRepository = mock(UserSubscriptionRepository.class);
  @SuppressWarnings("unchecked")
  private final ObjectProvider<PayOS> payOSProvider = mock(ObjectProvider.class);

  private PaymentService service;
  private MockedStatic<SecurityUtil> security;
  private User user;
  private final SubscriptionPlan plus = SubscriptionPlan.builder().id("PLUS").priceVnd(69_000L).build();

  @BeforeEach
  void setUp() {
    service = new PaymentService(payOSProvider, userRepository, paymentRepository, planRepository, subscriptionRepository);
    ReflectionTestUtils.setField(service, "simulate", true);

    user = User.builder().id(UUID.randomUUID()).email("me@test.vn").build();
    security = mockStatic(SecurityUtil.class);
    security.when(SecurityUtil::getCurrentUserEmail).thenReturn("me@test.vn");
    when(userRepository.findByEmail("me@test.vn")).thenReturn(Optional.of(user));
    when(planRepository.findById("PLUS")).thenReturn(Optional.of(plus));
    when(subscriptionRepository.findByUserId(user.getId())).thenReturn(Optional.empty());
  }

  @AfterEach
  void tearDown() {
    security.close();
  }

  private PaymentHistory pending(User owner) {
    return PaymentHistory.builder().user(owner).planId("PLUS").amountVnd(69_000L)
        .status("PENDING").payosOrderId("123").build();
  }

  @Test
  @DisplayName("Tạo link giả: lưu PENDING, trả trang /payment/simulate, không gọi payOS")
  void createsSimulatedLink() {
    PaymentLinkResponse res = service.createPaymentLink("PLUS");

    assertThat(res.getCheckoutUrl()).startsWith("/payment/simulate?orderCode=").contains("plan=PLUS");
    ArgumentCaptor<PaymentHistory> saved = ArgumentCaptor.forClass(PaymentHistory.class);
    verify(paymentRepository).save(saved.capture());
    assertThat(saved.getValue().getStatus()).isEqualTo("PENDING");
    verifyNoInteractions(payOSProvider);
  }

  @Test
  @DisplayName("Xác nhận → giao dịch PAID, gói được kích hoạt")
  void confirmActivates() {
    PaymentHistory p = pending(user);
    when(paymentRepository.findByPayosOrderId("123")).thenReturn(Optional.of(p));

    service.confirmSimulated("123");

    assertThat(p.getStatus()).isEqualTo("PAID");
    ArgumentCaptor<UserSubscription> sub = ArgumentCaptor.forClass(UserSubscription.class);
    verify(subscriptionRepository).save(sub.capture());
    assertThat(sub.getValue().getPlanId()).isEqualTo("PLUS");
  }

  @Test
  @DisplayName("Giao dịch của người khác → Forbidden")
  void rejectsOthersPayment() {
    User other = User.builder().id(UUID.randomUUID()).email("other@test.vn").build();
    when(paymentRepository.findByPayosOrderId("123")).thenReturn(Optional.of(pending(other)));

    assertThatThrownBy(() -> service.confirmSimulated("123")).isInstanceOf(ForbiddenException.class);
    verify(subscriptionRepository, never()).save(any());
  }

  @Test
  @DisplayName("Tắt giả lập (server thật) → endpoint xác nhận không dùng được")
  void disabledInProd() {
    ReflectionTestUtils.setField(service, "simulate", false);
    when(paymentRepository.findByPayosOrderId("123")).thenReturn(Optional.of(pending(user)));

    assertThatThrownBy(() -> service.confirmSimulated("123")).isInstanceOf(NotFoundException.class);
    verify(subscriptionRepository, never()).save(any());
  }

  @Test
  @DisplayName("Hủy → CANCELLED")
  void cancel() {
    PaymentHistory p = pending(user);
    when(paymentRepository.findByPayosOrderId("123")).thenReturn(Optional.of(p));

    service.cancelSimulated("123");

    assertThat(p.getStatus()).isEqualTo("CANCELLED");
  }
}
