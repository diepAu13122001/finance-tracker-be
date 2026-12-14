package com.diepau1312.financeTrackerBE.dto.household;

import com.diepau1312.financeTrackerBE.entity.ItemReview;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
public class ReviewResponse {
  private UUID id;
  private Short rating;
  private String reviewText;
  private Boolean wouldBuyAgain;
  private LocalDateTime reviewedAt;
  private LocalDateTime updatedAt;
  private String reviewerName;
  /** true nếu là đánh giá của người đang xem (được sửa/xóa) */
  private boolean mine;

  public static ReviewResponse from(ItemReview r, UUID currentUserId, String reviewerName) {
    return ReviewResponse.builder()
        .id(r.getId())
        .rating(r.getRating())
        .reviewText(r.getReviewText())
        .wouldBuyAgain(r.getWouldBuyAgain())
        .reviewedAt(r.getReviewedAt())
        .updatedAt(r.getUpdatedAt())
        .reviewerName(reviewerName)
        .mine(r.getUser() != null && r.getUser().getId().equals(currentUserId))
        .build();
  }
}
