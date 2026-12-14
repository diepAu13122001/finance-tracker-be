package com.diepau1312.financeTrackerBE.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/** Vé dùng một lần để frontend đổi lấy JWT sau khi đăng nhập mạng xã hội. Khóa là SHA-256 của vé. */
@Entity
@Table(name = "oauth_login_tickets")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OAuthLoginTicket {

  @Id
  @Column(name = "ticket_hash", length = 64)
  private String ticketHash;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  @Column(name = "expires_at", nullable = false)
  private LocalDateTime expiresAt;

  @Column(name = "created_at", nullable = false)
  @Builder.Default
  private LocalDateTime createdAt = LocalDateTime.now();
}
