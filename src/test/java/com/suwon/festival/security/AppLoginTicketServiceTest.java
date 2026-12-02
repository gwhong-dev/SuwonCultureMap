package com.suwon.festival.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

// 1회용 토큰: 60초 지나면 못 씀 · challenge 계산은 앱(Swift)과 같아야 함
class AppLoginTicketServiceTest {

  @Test
  void expiredToken_isRejected() {
    AppLoginTicketService service = new AppLoginTicketService();
    Instant start = Instant.parse("2026-12-02T00:00:00Z");
    service.setClock(Clock.fixed(start, ZoneOffset.UTC));
    String verifier = "v".repeat(43);
    String token = service.issue(5L, AppLoginTicketService.challengeOf(verifier));

    service.setClock(Clock.fixed(start.plus(AppLoginTicketService.LIFETIME), ZoneOffset.UTC));
    assertThat(service.consume(token, verifier)).isNull();
  }

  @Test
  void freshToken_returnsMember() {
    AppLoginTicketService service = new AppLoginTicketService();
    String verifier = "v".repeat(43);
    String token = service.issue(5L, AppLoginTicketService.challengeOf(verifier));
    assertThat(service.consume(token, verifier)).isEqualTo(5L);
  }

  @Test
  void challenge_isBase64UrlSha256() {
    // openssl dgst -sha256 -binary | base64(url, 패딩 없음) 로 따로 계산한 값 — 앱(Swift)도 같은 계산
    assertThat(AppLoginTicketService.challengeOf("suwon-test-verifier"))
        .isEqualTo("PUkzB8-3afvp9DJ0Fau5A9b02u3_cKBqUcXlWEhTFvE");
  }
}
