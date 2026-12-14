package com.diepau1312.financeTrackerBE.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "notifications")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /** ITEM_EXPIRING | ITEM_RESTOCK | SUBSCRIPTION_EXPIRING | REMINDER_DUE | REMINDER_OVERDUE | FAMILY */
    @Column(nullable = false, length = 50)
    private String type;

    @Column(length = 200)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String message;

    /** UUID của household_item hoặc subscription liên quan */
    @Column(name = "related_id")
    private UUID relatedId;

    /** Khóa chống trùng theo kỳ, vd "REM:<id>:2026-12-20:DUE" */
    @Column(name = "dedupe_key", length = 150)
    private String dedupeKey;

    /** Đường dẫn FE để mở khi bấm vào, vd "/reminders" */
    @Column(length = 200)
    private String link;

    @Column(name = "is_read", nullable = false)
    @Builder.Default
    private Boolean isRead = false;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;
}