package com.diepau1312.financeTrackerBE.controller;

import com.diepau1312.financeTrackerBE.annotation.RequiresPlan;
import com.diepau1312.financeTrackerBE.dto.price.*;
import com.diepau1312.financeTrackerBE.service.PriceTrackerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@Tag(name = "Price tracker", description = "Premium — lưu giá trước khi mua, biết giá rẻ nhất 3 tháng")
@RestController
@RequestMapping("/api/price-tracker")
@RequiredArgsConstructor
public class PriceTrackerController {

  private final PriceTrackerService service;

  @PostMapping("/scan")
  @RequiresPlan("PREMIUM")
  @Operation(summary = "AI đọc nhiều ảnh chụp màn hình (≤ 8) → tên, giá, nơi bán. CHƯA lưu, ảnh không được lưu.",
      description = "Mỗi ảnh đọc được tính 1 lượt AI.")
  public ResponseEntity<PriceScanResponse> scan(@Valid @RequestBody PriceScanRequest request) {
    return ResponseEntity.ok(service.scan(request));
  }

  @PostMapping("/records")
  @RequiresPlan("PREMIUM")
  @Operation(summary = "Lưu một hoặc nhiều mức giá (sau khi người dùng xác nhận kết quả đọc ảnh, hoặc nhập tay)")
  public ResponseEntity<List<PriceWatchResponse>> saveRecords(@Valid @RequestBody PriceRecordBatchRequest request) {
    return ResponseEntity.ok(service.saveRecords(request.getRecords()));
  }

  @DeleteMapping("/records/{recordId}")
  @RequiresPlan("PREMIUM")
  public ResponseEntity<Void> deleteRecord(@PathVariable UUID recordId) {
    service.deleteRecord(recordId);
    return ResponseEntity.noContent().build();
  }

  @GetMapping
  @RequiresPlan("PREMIUM")
  @Operation(summary = "Danh sách món đang theo dõi + giá thấp nhất/cao nhất/trung bình 90 ngày")
  public ResponseEntity<List<PriceWatchResponse>> list() {
    return ResponseEntity.ok(service.list());
  }

  @PostMapping
  @RequiresPlan("PREMIUM")
  public ResponseEntity<PriceWatchResponse> create(@Valid @RequestBody PriceWatchRequest request) {
    return ResponseEntity.ok(service.createWatch(request));
  }

  @GetMapping("/{id}")
  @RequiresPlan("PREMIUM")
  public ResponseEntity<PriceWatchResponse> get(@PathVariable UUID id) {
    return ResponseEntity.ok(service.get(id));
  }

  @GetMapping("/{id}/check")
  @RequiresPlan("PREMIUM")
  @Operation(summary = "Giá này có rẻ nhất 3 tháng không? (không lưu)")
  public ResponseEntity<PriceCheckResponse> check(@PathVariable UUID id, @RequestParam long price) {
    return ResponseEntity.ok(service.check(id, price));
  }

  @PutMapping("/{id}")
  @RequiresPlan("PREMIUM")
  public ResponseEntity<PriceWatchResponse> update(@PathVariable UUID id, @Valid @RequestBody PriceWatchRequest request) {
    return ResponseEntity.ok(service.updateWatch(id, request));
  }

  @DeleteMapping("/{id}")
  @RequiresPlan("PREMIUM")
  public ResponseEntity<Void> delete(@PathVariable UUID id) {
    service.deleteWatch(id);
    return ResponseEntity.noContent().build();
  }
}
