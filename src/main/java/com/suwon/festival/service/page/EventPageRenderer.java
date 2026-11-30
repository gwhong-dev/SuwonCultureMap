package com.suwon.festival.service.page;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.suwon.festival.entity.Event;

// 행사별 페이지 (/events/{id}) HTML 만들기 — 개선 28번 (docs/decisions/2026-11-30-event-pages.md)
//  - 화면은 첫 화면(static/index.html) 그대로 + 서버가 head 를 그 행사 것으로 채움:
//    title · description · og(카카오톡 · 메신저 미리보기) · canonical(대표 주소) · JSON-LD(검색엔진용 행사 정보)
//  - JS 를 안 돌리는 검색 로봇용으로 행사 글을 <noscript> 본문에도 넣음 (JS 가 켜진 사람 화면은 안 바뀜)
//  - 행사 글은 전부 HTML 이스케이프, JSON-LD 는 < > & 를 \\u 로 바꿔 </script> 로 끊기지 않게 함
@Component
public class EventPageRenderer {

  public static final String SITE_URL = "https://suwonbible.com"; // robots.txt · index.html og:url 과 같은 운영 주소
  static final String SITE_NAME = "수원바이블 · 수원 문화지도";
  private static final String DEFAULT_IMAGE = SITE_URL + "/brand/og-image.png";
  private static final int DESCRIPTION_MAX = 150;
  private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy.MM.dd");
  private static final ObjectMapper JSON = new ObjectMapper();

  private static final Pattern TITLE = Pattern.compile("<title[^>]*>[^<]*</title>");
  private static final Pattern IMAGE_SIZE = Pattern.compile("\\s*<meta property=\"og:image:(width|height)\" content=\"[^\"]*\" />");

  private final String template;

  public EventPageRenderer() {
    this(readIndex());
  }

  EventPageRenderer(String template) {
    this.template = template;
  }

  private static String readIndex() {
    try {
      return new ClassPathResource("static/index.html").getContentAsString(StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException("static/index.html 을 읽지 못함", e);
    }
  }

  public static String pageUrl(long id) {
    return SITE_URL + "/events/" + id;
  }

  // 그 행사의 페이지
  public String render(Event event) {
    String url = pageUrl(event.getId());
    String title = event.getTitle() + " - " + SITE_NAME;
    String description = description(event);
    String image = imageUrl(event.getImageUrl());

    String html = template;
    // title 의 data-i18n 을 뺌 → 화면 언어 적용(i18n.js)이 행사 제목을 사이트 이름으로 덮지 않음
    html = TITLE.matcher(html).replaceFirst(Matcher.quoteReplacement("<title>" + esc(title) + "</title>"));
    html = meta(html, "name=\"description\"", description);
    html = meta(html, "property=\"og:title\"", event.getTitle());
    html = meta(html, "property=\"og:description\"", description);
    html = meta(html, "property=\"og:url\"", url);
    html = meta(html, "property=\"og:image\"", image);
    // 기본 공유 그림(1200x630)의 크기 줄은 포스터에는 맞지 않아 뺌
    if (!image.equals(DEFAULT_IMAGE)) html = IMAGE_SIZE.matcher(html).replaceAll("");
    html = canonical(html, url);
    String jsonLd = jsonLd(event, url, description, image);
    if (jsonLd != null) {
      html = html.replaceFirst("</head>",
          Matcher.quoteReplacement("  <script type=\"application/ld+json\">" + jsonLd + "</script>\n  </head>"));
    }
    return html.replaceFirst("<body>", Matcher.quoteReplacement("<body>\n" + noscript(event)));
  }

  // 없는 행사 (지워진 인스타 행사 등): 첫 화면 그대로 + 검색엔진에는 올리지 않음
  public String notFound() {
    return template.replaceFirst("</head>",
        Matcher.quoteReplacement("  <meta name=\"robots\" content=\"noindex\" />\n  </head>"));
  }

  // ----- head -----

  private static String meta(String html, String key, String value) {
    Pattern p = Pattern.compile("(<meta " + Pattern.quote(key) + " content=\")[^\"]*(\")");
    return p.matcher(html).replaceFirst("$1" + Matcher.quoteReplacement(esc(value)) + "$2");
  }

  private static String canonical(String html, String url) {
    return html.replaceFirst("(<link rel=\"canonical\" href=\")[^\"]*(\")", "$1" + Matcher.quoteReplacement(url) + "$2");
  }

  // 미리보기 · 검색 설명: "기간 · 장소 · 분류. 소개 앞부분" (150자 안)
  static String description(Event event) {
    List<String> head = new ArrayList<>();
    String period = period(event.getStartDate(), event.getEndDate());
    if (period != null) head.add(period);
    String place = placeName(event);
    if (place != null) head.add(place);
    if (notBlank(event.getCategory())) head.add(event.getCategory().strip());
    String text = String.join(" · ", head);
    String info = oneLine(event.getInfo());
    if (info != null) text = text.isEmpty() ? info : text + ". " + info;
    if (text.isEmpty()) text = "수원의 공연 · 전시 · 축제를 지도에서 한눈에";
    // 글자(코드 포인트) 단위로 자름 → 이모지(UTF-16 두 칸)가 반쪽으로 남아 ? 로 깨지지 않음 (#276 검증)
    if (text.codePointCount(0, text.length()) <= DESCRIPTION_MAX) return text;
    return text.substring(0, text.offsetByCodePoints(0, DESCRIPTION_MAX - 1)).stripTrailing() + "…";
  }

  static String period(LocalDate start, LocalDate end) {
    if (start == null && end == null) return null;
    if (start == null) return "~ " + DAY.format(end);
    if (end == null) return DAY.format(start) + " ~";
    if (start.equals(end)) return DAY.format(start);
    return DAY.format(start) + " ~ " + DAY.format(end);
  }

  private static String placeName(Event event) {
    if (notBlank(event.getPlace())) return event.getPlace().strip();
    if (notBlank(event.getDistrict())) return "수원시 " + event.getDistrict();
    return null;
  }

  // 공유 그림: 재단 포스터(절대 주소) · 인스타 사진(/media/insta/.. → 운영 주소 붙임), 없으면 서비스 공유 그림
  static String imageUrl(String imageUrl) {
    if (!notBlank(imageUrl)) return DEFAULT_IMAGE;
    String u = imageUrl.strip();
    if (u.startsWith("https://") || u.startsWith("http://")) return u;
    if (u.startsWith("/") && !u.startsWith("//")) return SITE_URL + u;
    return DEFAULT_IMAGE;
  }

  // schema.org Event. 시작일이 없으면 검색엔진이 행사로 받지 않아 넣지 않음
  static String jsonLd(Event event, String url, String description, String image) {
    if (event.getStartDate() == null) return null;
    Map<String, Object> place = new LinkedHashMap<>();
    place.put("@type", "Place");
    String placeName = placeName(event);
    place.put("name", placeName != null ? placeName : "수원시");
    Map<String, Object> address = new LinkedHashMap<>();
    address.put("@type", "PostalAddress");
    address.put("addressLocality", notBlank(event.getDistrict()) ? "수원시 " + event.getDistrict() : "수원시");
    address.put("addressRegion", "경기도");
    address.put("addressCountry", "KR");
    place.put("address", address);
    if (event.getLatitude() != null && event.getLongitude() != null) {
      Map<String, Object> geo = new LinkedHashMap<>();
      geo.put("@type", "GeoCoordinates");
      geo.put("latitude", event.getLatitude());
      geo.put("longitude", event.getLongitude());
      place.put("geo", geo);
    }

    Map<String, Object> ld = new LinkedHashMap<>();
    ld.put("@context", "https://schema.org");
    ld.put("@type", "Event");
    ld.put("name", event.getTitle());
    ld.put("startDate", event.getStartDate().toString());
    ld.put("endDate", (event.getEndDate() != null ? event.getEndDate() : event.getStartDate()).toString());
    ld.put("eventAttendanceMode", "https://schema.org/OfflineEventAttendanceMode");
    ld.put("eventStatus", "https://schema.org/EventScheduled");
    ld.put("location", place);
    ld.put("image", List.of(image));
    ld.put("description", description);
    ld.put("url", url);
    if (notBlank(event.getHost())) {
      Map<String, Object> organizer = new LinkedHashMap<>();
      organizer.put("@type", "Organization");
      organizer.put("name", event.getHost().strip());
      ld.put("organizer", organizer);
    }
    try {
      return JSON.writeValueAsString(ld).replace("<", "\\u003c").replace(">", "\\u003e").replace("&", "\\u0026");
    } catch (JsonProcessingException e) {
      return null;
    }
  }

  // ----- <noscript> 본문: JS 없이 읽는 검색 로봇 · 브라우저용 행사 글 -----

  static String noscript(Event event) {
    StringBuilder b = new StringBuilder();
    b.append("    <noscript>\n      <article class=\"ssr-event\">\n");
    b.append("        <p class=\"ssr-event-site\"><a href=\"/\">").append(esc(SITE_NAME)).append("</a></p>\n");
    b.append("        <h1>").append(esc(event.getTitle())).append("</h1>\n");
    if (notBlank(event.getImageUrl())) {
      b.append("        <img src=\"").append(esc(imageUrl(event.getImageUrl()))).append("\" alt=\"")
          .append(esc(event.getTitle())).append(" 포스터\" />\n");
    }
    b.append("        <dl>\n");
    row(b, "분류", event.getCategory());
    row(b, "기간", period(event.getStartDate(), event.getEndDate()));
    row(b, "시간", event.getTimeText());
    row(b, "장소", placeName(event));
    row(b, "요금", event.getFee());
    row(b, "문의", event.getContact());
    row(b, "주최", event.getHost());
    b.append("        </dl>\n");
    if (notBlank(event.getInfo())) {
      for (String line : event.getInfo().strip().split("\\R+")) {
        if (notBlank(line)) b.append("        <p>").append(esc(line.strip())).append("</p>\n");
      }
    }
    String link = event.getLink();
    if (notBlank(link) && (link.startsWith("https://") || link.startsWith("http://"))) {
      b.append("        <p><a href=\"").append(esc(link.strip())).append("\" rel=\"noopener\">원문 보기</a></p>\n");
    }
    b.append("      </article>\n    </noscript>");
    return b.toString();
  }

  private static void row(StringBuilder b, String label, String value) {
    if (!notBlank(value)) return;
    b.append("          <dt>").append(label).append("</dt><dd>").append(esc(value.strip())).append("</dd>\n");
  }

  private static String oneLine(String text) {
    if (!notBlank(text)) return null;
    return text.strip().replaceAll("\\s+", " ");
  }

  private static boolean notBlank(String s) {
    return s != null && !s.isBlank();
  }

  private static String esc(String s) {
    return HtmlUtils.htmlEscape(s == null ? "" : s, "UTF-8");
  }
}
