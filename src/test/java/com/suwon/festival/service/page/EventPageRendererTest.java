package com.suwon.festival.service.page;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.suwon.festival.entity.Event;

// 행사별 페이지 HTML (개선 28번): 실제 static/index.html 에 행사 head · JSON-LD · noscript 본문을 채우는지
class EventPageRendererTest {

  private final EventPageRenderer renderer = new EventPageRenderer();

  private static Event event(long id, String title, String imageUrl, LocalDate start, LocalDate end) {
    Event e = Event.builder()
        .idx(id).title(title).category("전시")
        .latitude(37.2853).longitude(127.0136)
        .imageUrl(imageUrl)
        .info("첫 줄 소개\n둘째 줄 <b>굵게</b>")
        .pubDate(LocalDateTime.of(2026, 11, 1, 0, 0))
        .startDate(start).endDate(end)
        .link("https://www.swcf.or.kr/?p=1&idx=9")
        .place("수원시립미술관").timeText("10:00~18:00").fee("무료").contact("031-000-0000").host("수원문화재단")
        .build();
    ReflectionTestUtils.setField(e, "id", id);
    return e;
  }

  @Test
  void head_를_그_행사_제목_설명_미리보기_대표주소로_채움() {
    String html = renderer.render(event(42, "정조 특별전", "https://www.swcf.or.kr/poster.jpg",
        LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)));

    // data-i18n 이 빠져야 화면 언어 적용이 제목을 사이트 이름으로 덮지 않음
    assertThat(html).contains("<title>정조 특별전 - 수원바이블 · 수원 문화지도</title>").doesNotContain("data-i18n=\"meta.title\"");
    assertThat(html)
        .contains("<meta name=\"description\" content=\"2026.12.01 ~ 2026.12.31 · 수원시립미술관 · 전시. 첫 줄 소개 둘째 줄 &lt;b&gt;굵게&lt;/b&gt;\" />")
        .contains("<meta property=\"og:title\" content=\"정조 특별전\" />")
        .contains("<meta property=\"og:description\" content=\"2026.12.01 ~ 2026.12.31 · 수원시립미술관 · 전시. 첫 줄 소개")
        .contains("<meta property=\"og:url\" content=\"https://suwonbible.com/events/42\" />")
        .contains("<meta property=\"og:image\" content=\"https://www.swcf.or.kr/poster.jpg\" />")
        .contains("<link rel=\"canonical\" href=\"https://suwonbible.com/events/42\" />");
    // 포스터에는 기본 공유 그림(1200x630) 크기 줄이 맞지 않아 뺌
    assertThat(html).doesNotContain("og:image:width", "og:image:height");
    // 화면(JS · CSS)은 첫 화면 그대로
    assertThat(html).contains("<script src=\"/js/index.js\"></script>", "<script src=\"/event-url.js\"></script>");
  }

  @Test
  void JSON_LD_는_schema_org_Event_로_넣고_글자가_script_를_끊지_못함() {
    String html = renderer.render(event(7, "</script><script>alert(1)</script>", null,
        LocalDate.of(2026, 12, 5), null));

    String open = "<script type=\"application/ld+json\">";
    int start = html.indexOf(open);
    assertThat(start).isPositive().isLessThan(html.indexOf("</head>"));
    String ld = html.substring(start + open.length(), html.indexOf("</script>", start)); // 여는 태그 뒤 ~ 첫 </script> 앞
    assertThat(ld)
        .contains("\"@type\":\"Event\"", "\"startDate\":\"2026-12-05\"", "\"endDate\":\"2026-12-05\"")
        .contains("\"url\":\"https://suwonbible.com/events/7\"", "\"@type\":\"GeoCoordinates\"", "\"addressRegion\":\"경기도\"")
        .contains("\"organizer\":")
        .doesNotContain("<", ">") // 제목의 </script> 는 \u003c 로
        .contains("\\u003c/script\\u003e");
    // 제목 · 설명 칸도 이스케이프 → 실제 실행되는 script 태그가 생기지 않음
    assertThat(html).doesNotContain("<script>alert(1)</script>");
    assertThat(html).contains("<title>&lt;/script&gt;&lt;script&gt;alert(1)&lt;/script&gt; - ");
    // 사진이 없으면 서비스 공유 그림 + 크기 줄 유지
    assertThat(html).contains("content=\"https://suwonbible.com/brand/og-image.png\"", "og:image:width");
  }

  @Test
  void 시작일이_없으면_JSON_LD_를_넣지_않음() {
    String html = renderer.render(event(8, "날짜 모름 행사", null, null, null));

    assertThat(html).doesNotContain("application/ld+json");
    assertThat(html).contains("<meta name=\"description\" content=\"수원시립미술관 · 전시. 첫 줄 소개");
  }

  @Test
  void JS_없는_검색로봇용_noscript_본문에_행사_글을_이스케이프해서_넣음() {
    String html = renderer.render(event(9, "가을 \"음악\" 회", "/media/insta/123.jpg",
        LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 1)));

    int start = html.indexOf("<noscript>");
    assertThat(start).isGreaterThan(html.indexOf("<body>"));
    String body = html.substring(start, html.indexOf("</noscript>", start));
    assertThat(body)
        .contains("<article class=\"ssr-event\">", "<h1>가을 &quot;음악&quot; 회</h1>")
        .contains("<img src=\"https://suwonbible.com/media/insta/123.jpg\" alt=\"가을 &quot;음악&quot; 회 포스터\" />")
        .contains("<dt>기간</dt><dd>2026.12.01</dd>", "<dt>장소</dt><dd>수원시립미술관</dd>", "<dt>요금</dt><dd>무료</dd>")
        .contains("<p>첫 줄 소개</p>", "<p>둘째 줄 &lt;b&gt;굵게&lt;/b&gt;</p>")
        .contains("<a href=\"https://www.swcf.or.kr/?p=1&amp;idx=9\" rel=\"noopener\">원문 보기</a>");
    // 인스타 사진(우리 서버 경로)은 운영 주소를 붙여 미리보기에 씀
    assertThat(html).contains("<meta property=\"og:image\" content=\"https://suwonbible.com/media/insta/123.jpg\" />");
  }

  @Test
  void 없는_행사는_첫_화면_그대로에_검색엔진_제외() {
    String html = renderer.notFound();

    assertThat(html).contains("<meta name=\"robots\" content=\"noindex\" />", "<title data-i18n=\"meta.title\">");
    assertThat(html).contains("<link rel=\"canonical\" href=\"https://suwonbible.com/\" />");
  }

  @Test
  void 설명은_150자_안으로_자르고_기간은_모양대로() {
    Event e = event(10, "긴 소개", null, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 3));
    ReflectionTestUtils.setField(e, "info", "가".repeat(400));
    assertThat(EventPageRenderer.description(e)).hasSize(150).endsWith("…");
    // 자르는 자리에 이모지(UTF-16 두 칸)가 걸려도 반쪽 글자가 남지 않음
    ReflectionTestUtils.setField(e, "info", "🎉".repeat(400));
    String cut = EventPageRenderer.description(e);
    assertThat(cut.codePointCount(0, cut.length())).isEqualTo(150);
    assertThat(cut.codePoints().noneMatch(cp -> cp >= 0xD800 && cp <= 0xDFFF)).isTrue();

    assertThat(EventPageRenderer.period(null, LocalDate.of(2026, 1, 2))).isEqualTo("~ 2026.01.02");
    assertThat(EventPageRenderer.period(LocalDate.of(2026, 1, 2), null)).isEqualTo("2026.01.02 ~");
    assertThat(EventPageRenderer.imageUrl("javascript:alert(1)")).isEqualTo("https://suwonbible.com/brand/og-image.png");
    assertThat(EventPageRenderer.imageUrl("//evil.example/a.png")).isEqualTo("https://suwonbible.com/brand/og-image.png");
  }
}
