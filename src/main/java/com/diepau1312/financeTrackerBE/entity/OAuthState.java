package com.diepau1312.financeTrackerBE.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/** Một lần đăng nhập mạng xã hội đang dở. Khóa là SHA-256 của state, không lưu state gốc. */
@Entity
@Table(name = "oauth_states")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OAuthState {

  @Id
  @Column(name = "state_hash", length = 64)
  private String stateHash;

  @Column(nullable = false, length = 20)
  private String provider;

  /** PKCE code_verifier (chỉ Google dùng) */
  @Column(name = "code_verifier", length = 128)
  private String codeVerifier;

  /** nonce gắn vào id_token (Google, Apple) */
  @Column(length = 64)
  private String nonce;

  @Column(name = "expires_at", nullable = false)
  private LocalDateTime expiresAt;

  @Column(name = "created_at", nullable = false)
  @Builder.Default
  private LocalDateTime createdAt = LocalDateTime.now();
}
