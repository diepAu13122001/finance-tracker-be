package com.diepau1312.financeTrackerBE.controller;

import com.diepau1312.financeTrackerBE.annotation.RequiresPlan;
import com.diepau1312.financeTrackerBE.dto.ai.AIClassifyRequest;
import com.diepau1312.financeTrackerBE.dto.ai.AIClassifyResponse;
import com.diepau1312.financeTrackerBE.dto.ai.AIParseRequest;
import com.diepau1312.financeTrackerBE.dto.ai.AIParseResponse;
import com.diepau1312.financeTrackerBE.dto.ai.AIReceiptRequest;
import com.diepau1312.financeTrackerBE.service.GeminiService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Tag(name = "AI", description = "AI features — Plus plan required")
@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
public class AIController {

  private final GeminiService geminiService;
  private final com.diepau1312.financeTrackerBE.service.AiQuotaService aiQuotaService;

  @Operation(summary = "Số lượt AI đã dùng trong tháng / hạn mức theo gói")
  @org.springframework.web.bind.annotation.GetMapping("/usage")
  public ResponseEntity<java.util.Map<String, Object>> usage() {
    return ResponseEntity.ok(aiQuotaService.usage());
  }

  @Operation(summary = "Parse text tiếng Việt thành transaction", description = "Plus feature. Dùng key Gemini của hệ thống, người dùng không cần nhập key.")
  @PostMapping("/parse-transaction")
  @RequiresPlan("PLUS")
  public ResponseEntity<AIParseResponse> parseTransaction(
      @Valid @RequestBody AIParseRequest request) {
    aiQuotaService.consume(1);
    AIParseResponse res = geminiService.parseTransaction(request.getText());
    if (!res.isSuccess()) aiQuotaService.refund(1);
    return ResponseEntity.ok(res);
  }

  @Operation(summary = "Đọc ảnh hóa đơn thành giao dịch chi tiêu", description = "Plus feature. Ảnh base64 ≤ 5 MB; không lưu ảnh.")
  @PostMapping("/parse-receipt")
  @RequiresPlan("PLUS")
  public ResponseEntity<AIParseResponse> parseReceipt(
      @Valid @RequestBody AIReceiptRequest request) {
    aiQuotaService.consume(1);
    AIParseResponse res = geminiService.parseReceipt(request.getImageBase64().replaceAll("\\s", ""), request.getMimeType());
    if (!res.isSuccess()) aiQuotaService.refund(1);
    return ResponseEntity.ok(res);
  }

  @Operation(summary = "Phân loại sản phẩm gia đình", description = "Premium feature. Input: tên + thương hiệu → Output: category (SKINCARE/HOUSECARE/FOOD/CLOTHES/OTHER)")
  @PostMapping("/classify-item")
  @RequiresPlan("PREMIUM")
  public ResponseEntity<AIClassifyResponse> classifyItem(
      @Valid @RequestBody AIClassifyRequest request) {
    aiQuotaService.consume(1);
    AIClassifyResponse res = geminiService.classifyHouseholdItem(request.getName(), request.getBrand());
    if (!res.isSuccess()) aiQuotaService.refund(1);
    return ResponseEntity.ok(res);
  }
}