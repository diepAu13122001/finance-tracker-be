package com.diepau1312.financeTrackerBE.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;
import java.util.UUID;

/** Tài khoản Google / Facebook / Apple đã liên kết với một user. */
@Entity
@Table(name = "user_identities")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserIdentity {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  /** google | facebook | apple */
  @Column(nullable = false, length = 20)
  private String provider;

  /** Mã định danh cố định của người dùng ở nhà cung cấp (claim "sub" / id Facebook) */
  @Column(nullable = false, length = 255)
  private String subject;

  @Column(length = 255)
  private String email;

  @CreationTimestamp
  @Column(name = "created_at", updatable = false)
  private LocalDateTime createdAt;
}
