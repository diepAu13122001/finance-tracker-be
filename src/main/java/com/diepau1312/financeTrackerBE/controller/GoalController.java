package com.diepau1312.financeTrackerBE.controller;

import com.diepau1312.financeTrackerBE.annotation.RequiresPlan;
import com.diepau1312.financeTrackerBE.dto.goal.GoalOrderRequest;
import com.diepau1312.financeTrackerBE.dto.goal.GoalPinRequest;
import com.diepau1312.financeTrackerBE.dto.goal.GoalRequest;
import com.diepau1312.financeTrackerBE.dto.goal.GoalResponse;
import com.diepau1312.financeTrackerBE.service.GoalService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/goals")
@RequiredArgsConstructor
@Tag(name = "Goals", description = "Plus feature — mục tiêu tài chính theo danh mục")
public class GoalController {

  private final GoalService goalService;

  @GetMapping
  @RequiresPlan("PLUS")
  @Operation(summary = "Danh sách mục tiêu kèm tiến độ")
  public ResponseEntity<List<GoalResponse>> getAll() {
    return ResponseEntity.ok(goalService.getAll());
  }

  @PostMapping
  @RequiresPlan("PLUS")
  @Operation(summary = "Tạo mục tiêu (Plus tối đa 5, Premium không giới hạn)")
  public ResponseEntity<GoalResponse> create(@Valid @RequestBody GoalRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED).body(goalService.create(request));
  }

  @PutMapping("/{id}")
  @RequiresPlan("PLUS")
  @Operation(summary = "Cập nhật mục tiêu")
  public ResponseEntity<GoalResponse> update(@PathVariable UUID id, @Valid @RequestBody GoalRequest request) {
    return ResponseEntity.ok(goalService.update(id, request));
  }

  @PatchMapping("/{id}/pin")
  @RequiresPlan("PLUS")
  @Operation(summary = "Ghim / bỏ ghim mục tiêu lên trang chủ (tối đa 3)")
  public ResponseEntity<GoalResponse> pin(@PathVariable UUID id, @Valid @RequestBody GoalPinRequest request) {
    return ResponseEntity.ok(goalService.setPinned(id, request.getPinned()));
  }

  @PutMapping("/order")
  @RequiresPlan("PLUS")
  @Operation(summary = "Sắp xếp lại thứ tự mục tiêu")
  public ResponseEntity<List<GoalResponse>> reorder(@Valid @RequestBody GoalOrderRequest request) {
    return ResponseEntity.ok(goalService.reorder(request.getIds()));
  }

  @DeleteMapping("/{id}")
  @RequiresPlan("PLUS")
  @Operation(summary = "Xóa mục tiêu")
  public ResponseEntity<Void> delete(@PathVariable UUID id) {
    goalService.delete(id);
    return ResponseEntity.noContent().build();
  }
}
