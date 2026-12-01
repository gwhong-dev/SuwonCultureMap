package com.suwon.festival.service.caption;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.suwon.festival.entity.CaptionAiResult;
import com.suwon.festival.repository.CaptionAiResultRepository;

// 캡션 AI 앞단 — 결과 보관 · 하루 상한 · 호출 간격 · 429 뒤 멈춤. 저장소는 메모리 지도로 흉내 (DB 없이)
// 기다리기는 실제로 자지 않고 시계만 넘김 (slept 에 기록)
class CachedCaptionAiClientTest {

  private final Map<String, CaptionAiResult> store = new HashMap<>();
  private CaptionAiResultRepository repository;
  private MutableClock clock;
  private final List<Duration> slept = new ArrayList<>();

  // 정해 둔 답을 돌려주고 부른 횟수를 셈. failStatus 가 0 이 아니면 그 HTTP 상태로 실패
  static class CountingAi implements CaptionAiClient {
    int calls;
    int failStatus;
    Optional<ParsedEvent> answer = Optional.empty();

    @Override
    public Optional<ParsedEvent> parse(String blockText) {
      calls++;
      if (failStatus != 0) throw new GeminiCaptionClient.GeminiException("Gemini HTTP " + failStatus, failStatus);
      return answer;
    }
  }

  static class MutableClock extends Clock {
    Instant now;

    MutableClock(Instant now) {
      this.now = now;
    }

    @Override
    public java.time.ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(java.time.ZoneId zone) {
      return Clock.fixed(now, zone);
    }

    @Override
    public Instant instant() {
      return now;
    }
  }

  @BeforeEach
  void setUp() {
    repository = mock(CaptionAiResultRepository.class);
    when(repository.findById(anyString())).thenAnswer(i -> Optional.ofNullable(store.get(i.getArgument(0, String.class))));
    when(repository.save(any(CaptionAiResult.class))).thenAnswer(i -> {
      CaptionAiResult r = i.getArgument(0);
      store.put(r.getTextHash(), r);
      return r;
    });
    clock = new MutableClock(Instant.parse("2026-11-24T03:00:00Z")); // 한국 12시
  }

  private CachedCaptionAiClient cached(CaptionAiClient ai, int limit) {
    return new CachedCaptionAiClient(ai, "gemini-test", repository, clock, limit,
        CachedCaptionAiClient.MIN_INTERVAL, CachedCaptionAiClient.COOL_DOWN, d -> {
          slept.add(d);
          clock.now = clock.now.plus(d);
        });
  }

  @Test
  void 같은_원문은_AI를_한_번만_부르고_공백_차이는_같은_글() {
    CountingAi ai = new CountingAi();
    ai.answer = Optional.of(new ParsedEvent(true, "가을 음악회", "공연", LocalDate.of(2026, 11, 5), null, "19:00", "가상 아트홀"));
    CachedCaptionAiClient client = cached(ai, 10);

    Optional<ParsedEvent> first = client.parse("가을 음악회\n2026. 11. 5.");
    Optional<ParsedEvent> again = client.parse("  가을 음악회   2026. 11. 5. ");

    assertThat(ai.calls).isEqualTo(1);
    assertThat(again).isEqualTo(first);
    assertThat(store.values()).singleElement().satisfies(r -> {
      assertThat(r.getOutcome()).isEqualTo(CaptionAiResult.Outcome.EVENT);
      assertThat(r.getModel()).isEqualTo("gemini-test");
      assertThat(r.getTextHash()).hasSize(32);
    });
  }

  @Test
  void 행사_아님과_못_읽음도_보관해_다시_안_부름() {
    CountingAi notEvent = new CountingAi();
    notEvent.answer = Optional.of(new ParsedEvent(false, "무시할 값", null, null, null, null, null));
    CachedCaptionAiClient a = cached(notEvent, 10);
    assertThat(a.parse("공지 글")).get().satisfies(e -> {
      assertThat(e.isEvent()).isFalse();
      assertThat(e.title()).isNull(); // 행사 아님이면 읽은 값은 남기지 않음
    });
    a.parse("공지 글");
    assertThat(notEvent.calls).isEqualTo(1);

    CountingAi unreadable = new CountingAi();
    CachedCaptionAiClient b = cached(unreadable, 10);
    assertThat(b.parse("알 수 없는 글")).isEmpty();
    assertThat(b.parse("알 수 없는 글")).isEmpty();
    assertThat(unreadable.calls).isEqualTo(1);
  }

  @Test
  void 호출_실패는_보관하지_않아_다음에_다시_부름() {
    CountingAi ai = new CountingAi();
    ai.failStatus = 500;
    CachedCaptionAiClient client = cached(ai, 10);

    assertThatThrownBy(() -> client.parse("가을 음악회")).isInstanceOf(GeminiCaptionClient.GeminiException.class);
    assertThat(store).isEmpty();

    ai.failStatus = 0;
    client.parse("가을 음악회");
    assertThat(ai.calls).isEqualTo(2);
  }

  @Test
  void 하루_상한을_넘으면_예외_한국_날짜가_바뀌면_다시() {
    CountingAi ai = new CountingAi();
    CachedCaptionAiClient client = cached(ai, 2);

    client.parse("글 1");
    client.parse("글 2");
    assertThatThrownBy(() -> client.parse("글 3")).isInstanceOf(CachedCaptionAiClient.LimitReachedException.class);
    client.parse("글 1"); // 보관된 글은 상한과 상관없음
    assertThat(ai.calls).isEqualTo(2);

    clock.now = Instant.parse("2026-11-24T15:00:00Z"); // 한국 11/25 0시
    client.parse("글 3");
    assertThat(ai.calls).isEqualTo(3);
  }

  @Test
  void 칸_길이를_넘는_값은_잘라_보관() {
    CountingAi ai = new CountingAi();
    ai.answer = Optional.of(new ParsedEvent(true, "가".repeat(400), "공연", LocalDate.of(2026, 11, 5), null, null, null));
    cached(ai, 10).parse("긴 제목 글");
    assertThat(store.values()).singleElement()
        .satisfies(r -> assertThat(r.getTitle()).hasSize(CaptionAiResult.TITLE_MAX));
  }

  @Test
  void 호출_사이를_5초_띄우고_보관된_글은_기다리지_않음() {
    CountingAi ai = new CountingAi();
    CachedCaptionAiClient client = cached(ai, 10);

    client.parse("글 1"); // 첫 호출은 바로
    client.parse("글 2");
    clock.now = clock.now.plusSeconds(3); // 그 사이 3초가 지났으면 남은 2초만
    client.parse("글 3");
    client.parse("글 1"); // 보관된 글 → AI 안 부름, 안 기다림

    assertThat(ai.calls).isEqualTo(3);
    assertThat(slept).containsExactly(Duration.ofSeconds(5), Duration.ofSeconds(2));

    clock.now = clock.now.plusSeconds(60); // 오래 쉬었으면 바로
    client.parse("글 4");
    assertThat(slept).hasSize(2);
  }

  @Test
  void HTTP_429를_받으면_10분_동안_부르지_않고_하루_몫도_쓰지_않음() {
    CountingAi ai = new CountingAi();
    ai.failStatus = 429;
    CachedCaptionAiClient client = cached(ai, 2);

    assertThatThrownBy(() -> client.parse("글 1")).isInstanceOf(GeminiCaptionClient.GeminiException.class);
    ai.failStatus = 0;
    assertThatThrownBy(() -> client.parse("글 2")).isInstanceOf(CachedCaptionAiClient.RateLimitedException.class);
    assertThatThrownBy(() -> client.parse("글 3")).isInstanceOf(CachedCaptionAiClient.RateLimitedException.class);
    assertThat(ai.calls).isEqualTo(1);
    assertThat(store).isEmpty();

    clock.now = clock.now.plus(CachedCaptionAiClient.COOL_DOWN); // 쉬는 시간이 끝나면 다시
    client.parse("글 2");
    assertThat(ai.calls).isEqualTo(2);
    // 하루 몫 2회 = 429 난 1회 + 방금 1회 (쉬는 동안 막힌 호출은 몫을 쓰지 않음)
    assertThatThrownBy(() -> client.parse("글 3")).isInstanceOf(CachedCaptionAiClient.LimitReachedException.class);
  }

  @Test
  void 서버_오류_503은_멈추지_않고_다음_블록을_부름() {
    CountingAi ai = new CountingAi();
    ai.failStatus = 503;
    CachedCaptionAiClient client = cached(ai, 10);

    assertThatThrownBy(() -> client.parse("글 1")).isInstanceOf(GeminiCaptionClient.GeminiException.class);
    ai.failStatus = 0;
    client.parse("글 2");
    assertThat(ai.calls).isEqualTo(2);
  }

  @Test
  void 기다리다_중단되면_AI를_부르지_않고_중단_표시를_남기며_몫을_돌려줌() {
    CountingAi ai = new CountingAi();
    boolean[] interrupt = { true };
    CachedCaptionAiClient client = new CachedCaptionAiClient(ai, "gemini-test", repository, clock, 2,
        CachedCaptionAiClient.MIN_INTERVAL, CachedCaptionAiClient.COOL_DOWN, d -> {
          if (interrupt[0]) throw new InterruptedException();
          clock.now = clock.now.plus(d);
        });
    client.parse("글 1");
    try {
      assertThatThrownBy(() -> client.parse("글 2")).isInstanceOf(CachedCaptionAiClient.RateLimitedException.class);
      assertThat(Thread.currentThread().isInterrupted()).isTrue();
      assertThat(ai.calls).isEqualTo(1);
    } finally {
      Thread.interrupted(); // 다음 시험에 남기지 않음
    }
    interrupt[0] = false;
    client.parse("글 2"); // 하루 몫 2회 중 중단된 1회는 돌려받아 아직 남음
    assertThat(ai.calls).isEqualTo(2);
    assertThatThrownBy(() -> client.parse("글 3")).isInstanceOf(CachedCaptionAiClient.LimitReachedException.class);
  }
}
