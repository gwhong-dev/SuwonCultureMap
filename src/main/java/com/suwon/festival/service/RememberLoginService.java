package com.suwon.festival.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.suwon.festival.entity.LoginToken;
import com.suwon.festival.repository.LoginTokenRepository;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 로그인 유지 (결정 docs/decisions/2026-12-02-remember-login.md)
 *
 * 세션은 서버 메모리라 30분 미사용 · 재배포 때 사라짐 → 로그인 성공 때 30일짜리 쿠키를 함께 주고,
 * 세션에 로그인이 없는 요청이 이 쿠키를 들고 오면 RememberLoginFilter 가 세션을 다시 만든다.
 * - 쿠키 값 = 무작위 32바이트. DB 에는 SHA-256 해시만 (DB 가 새도 쿠키를 못 만듦)
 * - 쓸 때마다(하루 1번까지) 만료를 30일 뒤로 미룸. 값은 바꾸지 않음 → 동시 요청 · 여러 탭에서 꼬이지 않음
 * - 로그아웃 = 그 기기 토큰 삭제, 탈퇴 = 회원의 모든 토큰 삭제
 */
@Service
public class RememberLoginService {

  public static final String COOKIE = "suwon_remember";
  static final Duration LIFETIME = Duration.ofDays(30);
  /** 계속 써도 발급 뒤 이 기간이 지나면 다시 로그인 (쿠키가 새도 영원히 쓰지 못하게) */
  static final Duration MAX_AGE = Duration.ofDays(180);
  static final Duration TOUCH_INTERVAL = Duration.ofDays(1);
  private static final Pattern VALUE_FORMAT = Pattern.compile("[A-Za-z0-9_-]{43}");
  private static final SecureRandom RANDOM = new SecureRandom();

  private final LoginTokenRepository repository;
  private final boolean secureCookie;
  private Clock clock = Clock.systemUTC();

  @Autowired
  public RememberLoginService(LoginTokenRepository repository,
      @Value("${server.servlet.session.cookie.secure:false}") boolean secureCookie) {
    this.repository = repository;
    this.secureCookie = secureCookie;
  }

  // 시험용 (고정 시계)
  void setClock(Clock clock) {
    this.clock = clock;
  }

  /** 로그인 성공: 이 기기의 옛 토큰은 지우고 새 토큰 발급 */
  @Transactional
  public void issue(Long memberId, HttpServletRequest request, HttpServletResponse response) {
    LocalDateTime now = LocalDateTime.now(clock);
    readCookie(request).ifPresent(old -> repository.deleteByTokenHash(hash(old)));
    repository.deleteExpired(now);
    byte[] raw = new byte[32];
    RANDOM.nextBytes(raw);
    String value = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
    repository.save(new LoginToken(memberId, hash(value), now, now.plus(LIFETIME)));
    writeCookie(response, value, LIFETIME);
  }

  public boolean hasCookie(HttpServletRequest request) {
    return readCookie(request).isPresent();
  }

  /** 쿠키로 회원번호 찾기. 없거나 · 틀리거나 · 만료면 쿠키를 지우고 null */
  @Transactional
  public Long restore(HttpServletRequest request, HttpServletResponse response) {
    Optional<String> value = readCookie(request);
    if (value.isEmpty()) return null;
    LoginToken token = repository.findByTokenHash(hash(value.get())).orElse(null);
    LocalDateTime now = LocalDateTime.now(clock);
    if (token == null || token.isExpired(now)) {
      if (token != null) repository.delete(token);
      clearCookie(response);
      return null;
    }
    if (token.getLastUsedAt().plus(TOUCH_INTERVAL).isBefore(now)) {
      LocalDateTime cap = token.getCreatedAt().plus(MAX_AGE);
      LocalDateTime newExpiry = now.plus(LIFETIME).isAfter(cap) ? cap : now.plus(LIFETIME);
      token.touch(now, newExpiry);
      writeCookie(response, value.get(), Duration.between(now, newExpiry));
    }
    return token.getMemberId();
  }

  /** 만료된 행 청소: 새벽 4시 30분 하루 한 번 (로그인할 때도 함께 청소) */
  @Scheduled(cron = "0 30 4 * * *", zone = "Asia/Seoul")
  @Transactional
  public void purgeExpired() {
    repository.deleteExpired(LocalDateTime.now(clock));
  }

  /** 로그아웃: 이 기기 토큰 삭제 + 쿠키 지움 */
  @Transactional
  public void revoke(HttpServletRequest request, HttpServletResponse response) {
    readCookie(request).ifPresent(value -> repository.deleteByTokenHash(hash(value)));
    clearCookie(response);
  }

  public void clearCookie(HttpServletResponse response) {
    writeCookie(response, "", Duration.ZERO);
  }

  private void writeCookie(HttpServletResponse response, String value, Duration maxAge) {
    ResponseCookie cookie = ResponseCookie.from(COOKIE, value)
        .httpOnly(true)
        .secure(secureCookie)
        .sameSite("Lax") // 카카오 · 구글 · 네이버에서 돌아오는 이동(GET)에도 실려야 함
        .path("/")
        .maxAge(maxAge)
        .build();
    response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
  }

  // 모양이 맞는 값만 (긴 값 · 이상한 값으로 해시 · DB 조회를 하지 않음)
  private Optional<String> readCookie(HttpServletRequest request) {
    Cookie[] cookies = request.getCookies();
    if (cookies == null) return Optional.empty();
    for (Cookie cookie : cookies) {
      if (COOKIE.equals(cookie.getName()) && cookie.getValue() != null
          && VALUE_FORMAT.matcher(cookie.getValue()).matches()) {
        return Optional.of(cookie.getValue());
      }
    }
    return Optional.empty();
  }

  static String hash(String value) {
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.US_ASCII));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException impossible) {
      throw new IllegalStateException(impossible);
    }
  }
}
