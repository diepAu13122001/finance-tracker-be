package com.diepau1312.financeTrackerBE.controller;

import com.diepau1312.financeTrackerBE.dto.payment.CreatePaymentRequest;
import com.diepau1312.financeTrackerBE.dto.payment.PaymentLinkResponse;
import com.diepau1312.financeTrackerBE.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Payments", description = "Nâng cấp gói qua PayOS")
@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {

  private final PaymentService paymentService;

  @Operation(summary = "Báo giá từng gói cho người đang đăng nhập (mua mới / nâng cấp / đã sở hữu)")
  @GetMapping("/quotes")
  public ResponseEntity<java.util.List<PaymentService.Quote>> quotes() {
    return ResponseEntity.ok(paymentService.quotes());
  }

  @Operation(summary = "Tạo link thanh toán PayOS")
  @PostMapping("/create-link")
  public ResponseEntity<PaymentLinkResponse> createPaymentLink(
      @Valid @RequestBody CreatePaymentRequest request) {
    return ResponseEntity.ok(paymentService.createPaymentLink(request.getPlanId()));
  }

  @Operation(summary = "Xác nhận thanh toán giả lập (chỉ khi chạy local với PAYMENT_SIMULATE=true)")
  @PostMapping("/simulate/{orderCode}/confirm")
  public ResponseEntity<Void> confirmSimulated(@PathVariable String orderCode) {
    paymentService.confirmSimulated(orderCode);
    return ResponseEntity.noContent().build();
  }

  @Operation(summary = "Hủy thanh toán giả lập (chỉ khi chạy local với PAYMENT_SIMULATE=true)")
  @PostMapping("/simulate/{orderCode}/cancel")
  public ResponseEntity<Void> cancelSimulated(@PathVariable String orderCode) {
    paymentService.cancelSimulated(orderCode);
    return ResponseEntity.noContent().build();
  }
}