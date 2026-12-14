package com.diepau1312.financeTrackerBE.controller;

import com.diepau1312.financeTrackerBE.annotation.RequiresPlan;
import com.diepau1312.financeTrackerBE.dto.common.PageResponse;
import com.diepau1312.financeTrackerBE.dto.household.*;
import com.diepau1312.financeTrackerBE.entity.HouseholdItem.ItemCategory;
import com.diepau1312.financeTrackerBE.entity.HouseholdItem.ItemStatus;
import com.diepau1312.financeTrackerBE.service.HouseholdService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Tag(name = "Household", description = "Premium feature — theo dõi đồ dùng gia đình")
@RestController
@RequestMapping("/api/household")
@RequiredArgsConstructor
public class HouseholdController {

    private final HouseholdService householdService;

    @GetMapping
    @RequiresPlan("PREMIUM")
    @Operation(summary = "Danh sách đồ dùng (dùng chung trong gia đình)",
            description = "expiry: ALL | EXPIRED | D7 | D30 | D90 | NO_EXPIRY. "
                    + "sort: SMART (cần chú ý trước) | EXPIRY | NEWEST | NAME | PRICE_DESC | PURCHASE_DESC. "
                    + "groupId: id nhóm hoặc NONE (chưa phân nhóm).")
    public ResponseEntity<PageResponse<HouseholdItemResponse>> getAll(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @RequestParam(required = false) ItemStatus status,
            @RequestParam(required = false) ItemCategory category,
            @RequestParam(required = false) String groupId,
            @RequestParam(defaultValue = "ALL") HouseholdService.ExpiryWindow expiry,
            @RequestParam(defaultValue = "SMART") HouseholdService.SortBy sort,
            @RequestParam(required = false) String q) {

        return ResponseEntity.ok(PageResponse.from(
                householdService.search(page, size, status, category, groupId, expiry, sort, q)));
    }

    // ── Nhóm tùy chỉnh (đặt trước /{id} cho dễ đọc; Spring ưu tiên đường dẫn cố định) ──

    @GetMapping("/groups")
    @RequiresPlan("PREMIUM")
    public ResponseEntity<List<HouseholdGroupResponse>> getGroups() {
        return ResponseEntity.ok(householdService.getGroups());
    }

    @PostMapping("/groups")
    @RequiresPlan("PREMIUM")
    public ResponseEntity<HouseholdGroupResponse> createGroup(@Valid @RequestBody HouseholdGroupRequest request) {
        return ResponseEntity.ok(householdService.createGroup(request));
    }

    @PutMapping("/groups/order")
    @RequiresPlan("PREMIUM")
    public ResponseEntity<List<HouseholdGroupResponse>> reorderGroups(@Valid @RequestBody HouseholdGroupOrderRequest request) {
        return ResponseEntity.ok(householdService.reorderGroups(request.getIds()));
    }

    @PutMapping("/groups/{id}")
    @RequiresPlan("PREMIUM")
    public ResponseEntity<HouseholdGroupResponse> updateGroup(@PathVariable UUID id,
            @Valid @RequestBody HouseholdGroupRequest request) {
        return ResponseEntity.ok(householdService.updateGroup(id, request));
    }

    @DeleteMapping("/groups/{id}")
    @RequiresPlan("PREMIUM")
    @Operation(summary = "Xóa nhóm — các món trong nhóm chuyển về Chưa phân nhóm")
    public ResponseEntity<Void> deleteGroup(@PathVariable UUID id) {
        householdService.deleteGroup(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}")
    @RequiresPlan("PREMIUM")
    public ResponseEntity<HouseholdItemResponse> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(householdService.getById(id));
    }

    @PostMapping
    @RequiresPlan("PREMIUM")
    @Operation(summary = "Thêm đồ dùng mới")
    public ResponseEntity<HouseholdItemResponse> create(
            @Valid @RequestBody HouseholdItemRequest request) {
        return ResponseEntity.ok(householdService.create(request));
    }

    @PutMapping("/{id}")
    @RequiresPlan("PREMIUM")
    public ResponseEntity<HouseholdItemResponse> update(
            @PathVariable UUID id,
            @Valid @RequestBody HouseholdItemRequest request) {
        return ResponseEntity.ok(householdService.update(id, request));
    }

    @PatchMapping("/{id}/status")
    @RequiresPlan("PREMIUM")
    @Operation(summary = "Cập nhật trạng thái: IN_USE, FINISHED, NEED_RESTOCK")
    public ResponseEntity<HouseholdItemResponse> updateStatus(
            @PathVariable UUID id,
            @RequestParam ItemStatus status) {
        return ResponseEntity.ok(householdService.updateStatus(id, status));
    }

    @DeleteMapping("/{id}")
    @RequiresPlan("PREMIUM")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        householdService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/review")
    @RequiresPlan("PREMIUM")
    @Operation(summary = "Thêm hoặc sửa đánh giá của tôi (mỗi người 1 đánh giá / món)")
    public ResponseEntity<ReviewResponse> addReview(
            @PathVariable UUID id,
            @Valid @RequestBody ReviewRequest request) {
        return ResponseEntity.ok(householdService.addReview(id, request));
    }

    @PutMapping("/{id}/review")
    @RequiresPlan("PREMIUM")
    @Operation(summary = "Sửa đánh giá đã lưu")
    public ResponseEntity<ReviewResponse> updateReview(
            @PathVariable UUID id,
            @Valid @RequestBody ReviewRequest request) {
        return ResponseEntity.ok(householdService.addReview(id, request));
    }

    @DeleteMapping("/{id}/review")
    @RequiresPlan("PREMIUM")
    public ResponseEntity<Void> deleteReview(@PathVariable UUID id) {
        householdService.deleteReview(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/reviews")
    @RequiresPlan("PREMIUM")
    @Operation(summary = "Mọi đánh giá cho món này trong gia đình")
    public ResponseEntity<List<ReviewResponse>> getReviews(@PathVariable UUID id) {
        return ResponseEntity.ok(householdService.getReviews(id));
    }

    @GetMapping("/top-rated")
    @RequiresPlan("PREMIUM")
    @Operation(summary = "Top sản phẩm được đánh giá cao nhất")
    public ResponseEntity<List<Map<String, Object>>> getTopRated(
            @RequestParam(required = false) String category,
            @RequestParam(defaultValue = "10") int limit) {
        return ResponseEntity.ok(householdService.getTopRated(category, limit));
    }
}