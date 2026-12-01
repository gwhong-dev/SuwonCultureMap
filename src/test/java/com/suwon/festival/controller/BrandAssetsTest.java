package com.suwon.festival.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

// 서비스 브랜드(11/11): 이름 수원바이블 + 부제 수원 문화지도 · 아이콘 · manifest · 공유 이미지 · Pretendard 글꼴
// 로고 · 아이콘(11/13 B안): 헤더 = W4 워드마크 + 부제(아이콘 없음), 파비콘 · 앱 아이콘 = B2 메인 아이콘
@SpringBootTest
@ActiveProfiles("test")
class BrandAssetsTest {

  private static final String[] PAGES = { "/index.html", "/about.html", "/login.html", "/mypage.html", "/privacy.html" };

  @Autowired
  private WebApplicationContext context;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
  }

  @Test
  void 모든_화면의_탭_제목에_이름과_부제가_함께_있고_아이콘_글꼴을_연결함() throws Exception {
    for (String page : PAGES) {
      String html = body(page);
      assertThat(html).as(page)
          .containsPattern("<title[^>]*>[^<]*수원바이블 · 수원 문화지도</title>") // 화면 언어 표시(data-i18n)가 붙을 수 있음
          .contains("<meta name=\"theme-color\" content=\"#b4472a\" />")
          .contains("href=\"/brand/favicon.svg\"", "href=\"/brand/apple-touch-icon.png\"", "href=\"/brand/manifest.json\"")
          .contains("href=\"/css/fonts.css\"")
          .doesNotContain("fonts.googleapis.com", "fonts.gstatic.com");
    }
  }

  @Test
  void 첫_화면에_공유_미리보기_메타와_로고가_있음() throws Exception {
    String html = body("/index.html");
    assertThat(html)
        .contains("property=\"og:title\" content=\"수원바이블 · 수원 문화지도\"")
        .contains("property=\"og:image\" content=\"https://suwonbible.com/brand/og-image.png\"")
        .contains("class=\"topbar-brand\"", "class=\"home-logo\"")
        // 로고 = W4 워드마크 + 아래 줄 부제 (글자 윤곽 SVG). 도장(옛 로고)은 헤더에서 뺌
        .contains("href=\"/brand/logo.svg#wordmark\"", "href=\"/brand/logo.svg#tagline\"")
        .doesNotContain("logo.svg#seal", "brand-seal")
        .contains("aria-label=\"수원바이블 · 수원 문화지도\"");
  }

  @Test
  void 아이콘_공유이미지_글꼴_파일이_열림() throws Exception {
    String[][] files = {
        { "/favicon.ico", "image/" }, // 브라우저가 따로 묻는 기본 주소
        { "/brand/favicon.svg", "image/svg+xml" },
        { "/brand/favicon-32.png", "image/png" },
        { "/brand/apple-touch-icon.png", "image/png" },
        { "/brand/icon-192.png", "image/png" },
        { "/brand/icon-512.png", "image/png" },
        { "/brand/icon-any-192.png", "image/png" },
        { "/brand/icon-any-512.png", "image/png" },
        { "/brand/og-image.png", "image/png" },
        { "/brand/logo.svg", "image/svg+xml" },
        { "/brand/fonts/Pretendard-Regular.subset.woff2", "font/woff2" },
        { "/brand/fonts/Pretendard-Medium.subset.woff2", "font/woff2" },
        { "/brand/fonts/Pretendard-Bold.subset.woff2", "font/woff2" },
        { "/brand/fonts/OFL-LICENSE.txt", "text/plain" }, // 글꼴 라이선스(OFL)는 글꼴과 함께 배포
    };
    for (String[] f : files) {
      MockHttpServletResponse res = mockMvc.perform(get(f[0])).andReturn().getResponse();
      assertThat(res.getStatus()).as(f[0]).isEqualTo(200);
      assertThat(res.getContentType()).as(f[0]).startsWith(f[1]);
      assertThat(res.getContentAsByteArray().length).as(f[0]).isPositive();
    }
  }

  @Test
  void 로고_SVG는_글꼴_없이_윤곽으로_그리고_글꼴_라이선스를_적음() throws Exception {
    String sprite = body("/brand/logo.svg");
    assertThat(sprite)
        .contains("<symbol id=\"wordmark\"", "<symbol id=\"tagline\"")
        .contains("<symbol id=\"seal\"") // 도장은 인트로 1안 성문 장식에만 남김
        .doesNotContain("<symbol id=\"seal-sm\"")
        .contains("V-21A15 15 0 0 1") // W4 아치 (반원 지붕 + 직선 기둥, 아래 = 글자 기준선)
        .contains("SIL Open Font License")
        .doesNotContain("<text", "font-family", "@font-face"); // 글자는 path 로만
    // B2 메인 아이콘: 벽돌 원 + 성곽선 + SUWON / BIBLE 윤곽
    assertThat(body("/brand/favicon.svg"))
        .contains("<circle cx=\"100\" cy=\"100\" r=\"100\" fill=\"#b4472a\"", "M28 78H44V52", "<path", "SIL Open Font License")
        .doesNotContain("<text", "font-family");
  }

  @Test
  void manifest는_이름_벽돌색_아이콘_192_512를_담음() throws Exception {
    JsonNode m = new ObjectMapper().readTree(body("/brand/manifest.json"));
    assertThat(m.path("name").asText()).isEqualTo("수원바이블 · 수원 문화지도");
    assertThat(m.path("short_name").asText()).isEqualTo("수원바이블");
    assertThat(m.path("theme_color").asText()).isEqualTo("#b4472a");
    assertThat(m.path("icons").findValuesAsText("sizes")).containsExactly("192x192", "512x512", "192x192", "512x512");
  }

  @Test
  void manifest_아이콘은_any_와_maskable_을_따로_둠() throws Exception {
    // 개선 11번 (12/1): "any maskable" 한 장으로 두 용도를 겸하면 any(원 그대로)에선 여백이 커 작아 보이고
    // 크롬 · Lighthouse 도 권하지 않음 → any = 둥근 B2 아이콘(투명 바탕), maskable = 벽돌색 꽉 찬 바탕(안전 영역 안)
    JsonNode icons = new ObjectMapper().readTree(body("/brand/manifest.json")).path("icons");
    java.util.Map<String, java.util.List<String>> byPurpose = new java.util.HashMap<>();
    for (JsonNode i : icons) {
      String purpose = i.path("purpose").asText();
      assertThat(purpose).as(i.path("src").asText()).isIn("any", "maskable");
      byPurpose.computeIfAbsent(purpose, k -> new java.util.ArrayList<>()).add(i.path("sizes").asText());
      MockHttpServletResponse res = mockMvc.perform(get(i.path("src").asText())).andReturn().getResponse();
      assertThat(res.getStatus()).as(i.path("src").asText()).isEqualTo(200);
      // 실제 그림 크기가 sizes 와 같아야 함 (#278 검증 지적)
      java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(res.getContentAsByteArray()));
      assertThat(img.getWidth() + "x" + img.getHeight()).as(i.path("src").asText()).isEqualTo(i.path("sizes").asText());
    }
    // any 와 maskable 은 서로 다른 그림 (같은 파일을 두 번 적으면 겸용과 다를 바 없음)
    assertThat(icons.findValuesAsText("src")).doesNotHaveDuplicates();
    assertThat(byPurpose.get("any")).containsExactlyInAnyOrder("192x192", "512x512");
    assertThat(byPurpose.get("maskable")).containsExactlyInAnyOrder("192x192", "512x512");
  }

  private String body(String path) throws Exception {
    MockHttpServletResponse res = mockMvc.perform(get(path)).andReturn().getResponse();
    assertThat(res.getStatus()).as(path).isEqualTo(200);
    return res.getContentAsString(StandardCharsets.UTF_8);
  }
}
