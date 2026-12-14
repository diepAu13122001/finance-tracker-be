package com.diepau1312.financeTrackerBE.controller;

import com.diepau1312.financeTrackerBE.dto.family.FamilyNameRequest;
import com.diepau1312.financeTrackerBE.dto.family.FamilyResponse;
import com.diepau1312.financeTrackerBE.dto.family.JoinFamilyRequest;
import com.diepau1312.financeTrackerBE.service.FamilyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/**
 * Tài khoản gia đình. Tạo gia đình cần Premium tự mua (kiểm tra trong service);
 * tham gia bằng mã mời thì gói nào cũng được — thành viên sẽ nhận quyền Premium.
 * Sau khi tham gia/rời, frontend gọi /api/auth/refresh để token mang gói mới.
 */
@Tag(name = "Family", description = "Tài khoản gia đình — chủ Premium + tối đa 4 thành viên")
@RestController
@RequestMapping("/api/family")
@RequiredArgsConstructor
public class FamilyController {

  private final FamilyService familyService;

  @GetMapping
  @Operation(summary = "Gia đình của tôi (204 nếu chưa tham gia)")
  public ResponseEntity<FamilyResponse> getMine() {
    return familyService.getMyFamily()
        .map(ResponseEntity::ok)
        .orElseGet(() -> ResponseEntity.noContent().build());
  }

  @PostMapping
  @Operation(summary = "Tạo gia đình (cần Premium tự mua)")
  public ResponseEntity<FamilyResponse> create(@Valid @RequestBody FamilyNameRequest request) {
    return ResponseEntity.ok(familyService.create(request.getName()));
  }

  @PatchMapping
  public ResponseEntity<FamilyResponse> rename(@Valid @RequestBody FamilyNameRequest request) {
    return ResponseEntity.ok(familyService.rename(request.getName()));
  }

  @PostMapping("/join")
  @Operation(summary = "Tham gia bằng mã mời")
  public ResponseEntity<FamilyResponse> join(@Valid @RequestBody JoinFamilyRequest request) {
    return ResponseEntity.ok(familyService.join(request.getInviteCode()));
  }

  @PostMapping("/invite-code")
  @Operation(summary = "Đổi mã mời (mã cũ hết hiệu lực)")
  public ResponseEntity<FamilyResponse> regenerateCode() {
    return ResponseEntity.ok(familyService.regenerateInviteCode());
  }

  @DeleteMapping("/members/{userId}")
  public ResponseEntity<FamilyResponse> removeMember(@PathVariable UUID userId) {
    return ResponseEntity.ok(familyService.removeMember(userId));
  }

  @PostMapping("/leave")
  public ResponseEntity<Void> leave() {
    familyService.leave();
    return ResponseEntity.noContent().build();
  }

  @DeleteMapping
  @Operation(summary = "Giải tán gia đình (chủ nhà)")
  public ResponseEntity<Void> dissolve() {
    familyService.dissolve();
    return ResponseEntity.noContent().build();
  }
}
