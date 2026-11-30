package com.suwon.festival.controller;

import java.net.URI;
import java.util.List;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import com.suwon.festival.service.page.EventPageRenderer;
import com.suwon.festival.service.page.EventPageService;

import lombok.RequiredArgsConstructor;

// 행사별 페이지 /events/{id} + 서버가 만드는 sitemap.xml (개선 28번)
//  - 있음 200 · 합쳐져 숨은 행 302(대표 행사로) · 없음 404 + noindex
//  - 화면은 첫 화면과 같음. JS(event-url.js)가 주소의 번호로 그 행사 상세를 엶
//  - 예전 공유 링크 /?event=번호 도 그대로 열림 (첫 화면 HTML 의 canonical 은 / )
@Controller
@RequiredArgsConstructor
public class EventPageController {

  private static final MediaType HTML_UTF8 = new MediaType(MediaType.TEXT_HTML, java.nio.charset.StandardCharsets.UTF_8);
  private static final MediaType XML_UTF8 = new MediaType(MediaType.APPLICATION_XML, java.nio.charset.StandardCharsets.UTF_8);

  private final EventPageService eventPageService;

  // 숫자만 받음 → /events/abc 는 정적 파일 처리로 넘어가 404
  @GetMapping("/events/{id:\\d{1,18}}")
  public ResponseEntity<String> eventPage(@PathVariable long id) {
    EventPageService.Result result = eventPageService.find(id);
    // 302 + no-cache: 합치기는 동기화 때마다 다시 계산되어 대표가 바뀌거나 풀릴 수 있음
    //  → 301 은 브라우저가 무기한 저장해 A→B 를 기억한 채 서버가 B→A 로 바꾸면 무한 반복 (#276 검증)
    if (result instanceof EventPageService.Moved moved) {
      return ResponseEntity.status(HttpStatus.FOUND).cacheControl(CacheControl.noCache())
          .location(URI.create("/events/" + moved.targetId())).build();
    }
    if (result instanceof EventPageService.Page page) return html(HttpStatus.OK, page.html());
    return html(HttpStatus.NOT_FOUND, ((EventPageService.Missing) result).html());
  }

  // 공개 화면 3개 + 끝나지 않은 행사 페이지. 행사가 바뀌면 바로 반영되도록 요청마다 만듦 (행사 수십 건)
  @GetMapping("/sitemap.xml")
  public ResponseEntity<String> sitemap() {
    StringBuilder b = new StringBuilder();
    b.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
    b.append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");
    for (String path : List.of("/", "/about.html", "/privacy.html")) url(b, EventPageRenderer.SITE_URL + path);
    for (Long id : eventPageService.sitemapEventIds()) url(b, EventPageRenderer.pageUrl(id));
    b.append("</urlset>\n");
    return ResponseEntity.ok().contentType(XML_UTF8).cacheControl(CacheControl.noCache()).body(b.toString());
  }

  private static void url(StringBuilder b, String loc) {
    b.append("  <url>\n    <loc>").append(loc).append("</loc>\n  </url>\n");
  }

  // 정적 HTML 과 같이 no-cache (배포 뒤 바로 새 화면 — application.properties 의 정적 파일 설정과 맞춤)
  private static ResponseEntity<String> html(HttpStatus status, String body) {
    return ResponseEntity.status(status).contentType(HTML_UTF8).cacheControl(CacheControl.noCache()).body(body);
  }
}
