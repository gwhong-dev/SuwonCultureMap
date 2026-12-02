package com.suwon.festival.repository;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.suwon.festival.entity.LoginToken;

public interface LoginTokenRepository extends JpaRepository<LoginToken, Long> {
  Optional<LoginToken> findByTokenHash(String tokenHash);

  @Modifying
  @Query("DELETE FROM LoginToken t WHERE t.tokenHash = :hash")
  int deleteByTokenHash(@Param("hash") String tokenHash); // 로그아웃 (그 기기만)

  @Modifying
  @Query("DELETE FROM LoginToken t WHERE t.memberId = :memberId")
  int deleteByMemberId(@Param("memberId") Long memberId); // 회원 탈퇴

  @Modifying
  @Query("DELETE FROM LoginToken t WHERE t.expiresAt <= :now")
  int deleteExpired(@Param("now") LocalDateTime now); // 새로 발급할 때 지난 것 청소
}
