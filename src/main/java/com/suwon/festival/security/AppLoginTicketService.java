package com.suwon.festival.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

/**
 * iOS 앱 구글 로그인용 1회용 짧은 토큰.
 *
 * 구글은 웹뷰 안 로그인을 막아서, 앱은 iOS 로그인 창(ASWebAuthenticationSession)으로 구글 로그인을 한다.
 * 그 창의 쿠키는 앱 웹뷰와 따로라, 서버는 로그인 성공 뒤 세션 대신 이 토큰을 앱 주소(suwonbible://)로 넘기고,
 * 앱 웹뷰가 /api/auth/app-login 에서 토큰을 내면 그때 웹뷰 쪽 세션을 만든다.
 *
 * - 60초 · 1번만 쓸 수 있음. 서버 메모리에만 둠 (서버 1대, 재시작하면 사라져도 다시 로그인하면 그만)
 * - PKCE 처럼 앱이 처음에 challenge = SHA-256(verifier) 를 보내고, 교환 때 verifier 를 내야 통과.
 *   토큰이 새어도 verifier 는 앱 안에만 있어 쓸 수 없다
 */
@Component
public class AppLoginTicketService {

  static final Duration LIFETIME = Duration.ofSeconds(60);
  private static final int MAX_TICKETS = 1000; // 메모리 보호: 넘치면 만료된 것부터 정리, 그래도 넘치면 발급 거절
  // base64url(SHA-256) = 43자
  private static final Pattern CHALLENGE = Pattern.compile("[A-Za-z0-9_-]{43}");
  private static final SecureRandom RANDOM = new SecureRandom();

  private record Ticket(Long memberId, String challenge, Instant expiresAt) {}

  private final Map<String, Ticket> tickets = new ConcurrentHashMap<>();
  private Clock clock = Clock.systemUTC();

  // 시험용 (고정 시계)
  void setClock(Clock clock) {
    this.clock = clock;
  }

  public static boolean isValidChallenge(String challenge) {
    return challenge != null && CHALLENGE.matcher(challenge).matches();
  }

  /** 로그인 성공한 회원에게 토큰 발급. 너무 많이 쌓였으면 null */
  public String issue(Long memberId, String challenge) {
    if (!isValidChallenge(challenge)) throw new IllegalArgumentException("challenge 형식 오류");
    Instant now = clock.instant();
    if (tickets.size() >= MAX_TICKETS) {
      tickets.values().removeIf(t -> !t.expiresAt().isAfter(now));
      if (tickets.size() >= MAX_TICKETS) return null;
    }
    byte[] raw = new byte[32];
    RANDOM.nextBytes(raw);
    String token = base64url(raw);
    tickets.put(token, new Ticket(memberId, challenge, now.plus(LIFETIME)));
    return token;
  }

  /** 토큰 + verifier 가 맞으면 회원 번호. 맞든 틀리든 토큰은 이때 없어진다 (1회용) */
  public Long consume(String token, String verifier) {
    if (token == null || verifier == null) return null;
    Ticket ticket = tickets.remove(token);
    if (ticket == null) return null;
    if (!ticket.expiresAt().isAfter(clock.instant())) return null;
    byte[] expected = ticket.challenge().getBytes(StandardCharsets.US_ASCII);
    byte[] actual = challengeOf(verifier).getBytes(StandardCharsets.US_ASCII);
    return MessageDigest.isEqual(expected, actual) ? ticket.memberId() : null;
  }

  /** challenge = base64url(SHA-256(verifier)) — 앱(Swift)과 같은 계산 */
  public static String challengeOf(String verifier) {
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
      return base64url(digest);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private static String base64url(byte[] bytes) {
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }
}
