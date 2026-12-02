package com.suwon.festival.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 로그인 유지 토큰 (V12). 쿠키 값은 저장하지 않고 SHA-256 해시만 저장
@Entity
@Table(name = "login_token")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LoginToken {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "member_id", nullable = false)
  private Long memberId;

  @Column(name = "token_hash", nullable = false, length = 64, unique = true)
  private String tokenHash;

  @Column(name = "expires_at", nullable = false)
  private LocalDateTime expiresAt;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  @Column(name = "last_used_at", nullable = false)
  private LocalDateTime lastUsedAt;

  public LoginToken(Long memberId, String tokenHash, LocalDateTime now, LocalDateTime expiresAt) {
    this.memberId = memberId;
    this.tokenHash = tokenHash;
    this.createdAt = now;
    this.lastUsedAt = now;
    this.expiresAt = expiresAt;
  }

  public boolean isExpired(LocalDateTime now) {
    return !expiresAt.isAfter(now);
  }

  // 쓸 때마다 만료를 뒤로 미룸 (마지막 사용부터 30일)
  public void touch(LocalDateTime now, LocalDateTime newExpiresAt) {
    this.lastUsedAt = now;
    this.expiresAt = newExpiresAt;
  }
}
