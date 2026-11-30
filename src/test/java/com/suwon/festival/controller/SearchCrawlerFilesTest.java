package com.suwon.festival.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;

// 검색엔진(네이버 서치어드바이저 · 구글 서치콘솔)에 낼 robots.txt · sitemap.xml 이 실제 서버에서 200 으로 나오는지
//   sitemap.xml 은 서버가 만듦 (EventPageController) — 행사별 페이지 담기는 EventPageControllerTest
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class SearchCrawlerFilesTest {

  @Autowired
  private Environment env;

  private HttpResponse<String> get(String path) throws Exception {
    String port = env.getProperty("local.server.port");
    HttpClient client = HttpClient.newBuilder().proxy(HttpClient.Builder.NO_PROXY).build();
    HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).GET().build();
    return client.send(request, HttpResponse.BodyHandlers.ofString());
  }

  @Test
  void robots_txt_는_text_plain_으로_열리고_로그인_마이페이지_API_를_막되_행사목록과_사이트맵은_알림() throws Exception {
    HttpResponse<String> res = get("/robots.txt");

    assertThat(res.statusCode()).isEqualTo(200);
    assertThat(res.headers().firstValue("Content-Type")).hasValueSatisfying(t -> assertThat(t).startsWith("text/plain"));
    assertThat(res.body())
        .contains("User-agent: *", "Allow: /", "Disallow: /api/", "Disallow: /login.html", "Disallow: /mypage.html")
        .contains("Sitemap: https://suwonbible.com/sitemap.xml");
    // 첫 화면 행사 목록(/api/events)은 검색엔진이 화면을 그릴 때 받아야 하므로 열어 둠 (그 밖의 /api/ 는 막음)
    assertThat(res.body()).contains("Allow: /api/events$");
    // 사이트 전체를 막는 줄이 끼어들면 실패 (contains 는 "Disallow: /api/" 에도 걸려서 줄 단위로 비교)
    assertThat(res.body().lines().map(String::strip)).doesNotContain("Disallow: /", "Disallow: /*");
  }

  @Test
  void 행사별_페이지도_실제_서버에서_보안_헤더_CSP_가_붙음() throws Exception {
    HttpResponse<String> res = get("/events/987654321"); // 없는 행사 → 404 + 첫 화면

    assertThat(res.statusCode()).isEqualTo(404);
    assertThat(res.headers().firstValue("Content-Type")).hasValueSatisfying(t -> assertThat(t).startsWith("text/html"));
    assertThat(res.headers().firstValue("Content-Security-Policy")).isPresent();
    assertThat(res.body()).contains("<meta name=\"robots\" content=\"noindex\" />");
  }

  @Test
  void sitemap_xml_은_xml_로_열리고_공개_화면_세_개를_담음() throws Exception {
    HttpResponse<String> res = get("/sitemap.xml");

    assertThat(res.statusCode()).isEqualTo(200);
    assertThat(res.headers().firstValue("Content-Type")).hasValueSatisfying(t -> assertThat(t).contains("xml"));
    assertThat(res.body())
        .contains("http://www.sitemaps.org/schemas/sitemap/0.9")
        .contains("<loc>https://suwonbible.com/</loc>", "<loc>https://suwonbible.com/about.html</loc>",
            "<loc>https://suwonbible.com/privacy.html</loc>")
        .doesNotContain("?event=", "login.html", "mypage.html");
  }
}
