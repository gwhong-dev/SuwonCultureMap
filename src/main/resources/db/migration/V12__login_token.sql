-- V12: 로그인 유지 토큰 (결정 docs/decisions/2026-12-02-remember-login.md)
-- - 세션은 서버 메모리라 30분 미사용 · 서버 재배포 때 로그아웃됨 → 30일 유지 쿠키로 세션을 다시 만듦
-- - 쿠키 값(무작위 32바이트) 자체는 저장하지 않고 SHA-256 해시(64글자)만 저장 → DB 가 새도 쿠키를 만들 수 없음
-- - 로그아웃 = 그 기기 행 삭제, 탈퇴 = 회원의 모든 행 삭제 (MemberService.withdraw)
--
-- 되돌리기(필요할 때 수동):
--   DROP TABLE login_token;
--   DELETE FROM flyway_schema_history WHERE version = '12';

CREATE TABLE login_token (
  id           BIGINT       NOT NULL AUTO_INCREMENT,
  member_id    BIGINT       NOT NULL,
  token_hash   VARCHAR(64)  NOT NULL,
  expires_at   DATETIME(6)  NOT NULL,
  created_at   DATETIME(6)  NOT NULL,
  last_used_at DATETIME(6)  NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_login_token_hash UNIQUE (token_hash),
  CONSTRAINT fk_login_token_member FOREIGN KEY (member_id) REFERENCES member (id)
);

CREATE INDEX idx_login_token_expires ON login_token (expires_at);
