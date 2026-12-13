package com.diepau1312.financeTrackerBE.service;

import com.diepau1312.financeTrackerBE.config.PaymentConfigGuard;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("PaymentConfigGuard — chặn cấu hình thanh toán nguy hiểm ở prod")
class PaymentConfigGuardTest {

  private static final String PROD_RETURN = "https://app.example.vn/payment/success";
  private static final String PROD_CANCEL = "https://app.example.vn/payment/cancel";

  @Test
  void nonProd_allowsSimulateAndLocalhost() {
    assertThat(PaymentConfigGuard.findProblems(false, true, true,
        "http://localhost:5173/payment/success", "http://localhost/payment/cancel")).isEmpty();
  }

  @Test
  void prod_rejectsSimulate() {
    assertThat(PaymentConfigGuard.findProblems(true, true, false, PROD_RETURN, PROD_CANCEL))
        .singleElement().asString().contains("PAYMENT_SIMULATE");
  }

  @Test
  void prod_payOsConfigured_rejectsLocalhostRedirects() {
    assertThat(PaymentConfigGuard.findProblems(true, false, true,
        "http://localhost/payment/success", "http://127.0.0.1/payment/cancel"))
        .hasSize(2)
        .anyMatch(p -> p.contains("PAYOS_RETURN_URL"))
        .anyMatch(p -> p.contains("PAYOS_CANCEL_URL"));
  }

  @Test
  void prod_payOsNotConfigured_ignoresRedirectUrls() {
    assertThat(PaymentConfigGuard.findProblems(true, false, false,
        "http://localhost/payment/success", "http://localhost/payment/cancel")).isEmpty();
  }

  @Test
  void prod_validConfig_passes() {
    assertThat(PaymentConfigGuard.findProblems(true, false, true, PROD_RETURN, PROD_CANCEL)).isEmpty();
  }

  @Test
  void isLocalUrl_detectsLoopbackAndBlank() {
    assertThat(PaymentConfigGuard.isLocalUrl("")).isTrue();
    assertThat(PaymentConfigGuard.isLocalUrl("http://LOCALHOST:8080/x")).isTrue();
    assertThat(PaymentConfigGuard.isLocalUrl("http://[::1]/x")).isTrue();
    assertThat(PaymentConfigGuard.isLocalUrl(PROD_RETURN)).isFalse();
  }
}
