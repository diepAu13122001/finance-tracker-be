package com.diepau1312.financeTrackerBE.controller;

import com.diepau1312.financeTrackerBE.dto.reminder.*;
import com.diepau1312.financeTrackerBE.service.ReminderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@Tag(name = "Reminders", description = "Nhắc việc: tiền nhà, trả nợ, hóa đơn (Free 3, Plus/Premium không giới hạn)")
@RestController
@RequestMapping("/api/reminders")
@RequiredArgsConstructor
public class ReminderController {

  private final ReminderService service;

  @GetMapping
  @Operation(summary = "Nhắc việc của tôi + được chia sẻ trong gia đình, sắp theo hạn")
  public ResponseEntity<List<ReminderResponse>> list(@RequestParam(defaultValue = "false") boolean includeDone) {
    return ResponseEntity.ok(service.list(includeDone));
  }

  @GetMapping("/summary")
  public ResponseEntity<ReminderSummary> summary() {
    return ResponseEntity.ok(service.summary());
  }

  @PostMapping
  public ResponseEntity<ReminderResponse> create(@Valid @RequestBody ReminderRequest request) {
    return ResponseEntity.ok(service.create(request));
  }

  @PutMapping("/{id}")
  public ResponseEntity<ReminderResponse> update(@PathVariable UUID id, @Valid @RequestBody ReminderRequest request) {
    return ResponseEntity.ok(service.update(id, request));
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Void> delete(@PathVariable UUID id) {
    service.delete(id);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/{id}/pay")
  @Operation(summary = "Đã trả kỳ này (tùy chọn ghi giao dịch) → chuyển sang kỳ sau")
  public ResponseEntity<ReminderResponse> pay(@PathVariable UUID id,
                                              @Valid @RequestBody(required = false) ReminderPayRequest request) {
    return ResponseEntity.ok(service.markPaid(id, request));
  }

  @PostMapping("/{id}/skip")
  @Operation(summary = "Bỏ qua kỳ này")
  public ResponseEntity<ReminderResponse> skip(@PathVariable UUID id) {
    return ResponseEntity.ok(service.skip(id));
  }
}
