package com.suwon.festival.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.suwon.festival.entity.Landmark;
import com.suwon.festival.repository.LandmarkRepository;

// /api/landmarks — 명소 목록 (test 프로필, H2)
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class LandmarkControllerTest {

  @Autowired
  private WebApplicationContext context;

  @Autowired
  private LandmarkRepository landmarkRepository;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
    landmarkRepository.deleteAll();
  }

  private Landmark save(String source, String key, String name, String kind, Double lat, Double lng, boolean nonPublic) {
    LocalDateTime now = LocalDateTime.of(2026, 12, 2, 9, 0);
    Landmark l = Landmark.create(source, key, new Landmark.Content(name, kind, "1794년 창건", nonPublic,
        "https://example.com/a.jpg", "https://example.com/a", "본문", now), now);
    l.setCoordinates(lat, lng, Landmark.COORD_API);
    return landmarkRepository.save(l);
  }

  @Test
  void 종류_이름순으로_좌표_없는_곳까지_돌려줌() throws Exception {
    save(Landmark.SOURCE_PALACE, "1", "화령전", "화성행궁", 37.28, 127.01, true);
    save(Landmark.SOURCE_FORTRESS, "2", "장안문", "수원화성", 37.29, 127.01, false);
    save(Landmark.SOURCE_FORTRESS, "3", "용도", "수원화성", null, null, false);

    MockHttpServletResponse res = mockMvc.perform(get("/api/landmarks")).andReturn().getResponse();

    assertThat(res.getStatus()).isEqualTo(200);
    String body = res.getContentAsString(StandardCharsets.UTF_8);
    assertThat(body.indexOf("용도")).isLessThan(body.indexOf("장안문"));
    assertThat(body.indexOf("장안문")).isLessThan(body.indexOf("화령전"));
    assertThat(body).contains("\"name\":\"용도\",\"kind\":\"수원화성\",\"latitude\":null,\"longitude\":null")
        .contains("\"name\":\"화령전\",\"kind\":\"화성행궁\",\"latitude\":37.28,\"longitude\":127.01")
        .contains("\"nonPublic\":true")
        .doesNotContain("sourceKey").doesNotContain("lastSeenAt");
  }

  @Test
  void 명소가_없으면_빈_목록() throws Exception {
    MockHttpServletResponse res = mockMvc.perform(get("/api/landmarks")).andReturn().getResponse();
    assertThat(res.getStatus()).isEqualTo(200);
    assertThat(res.getContentAsString(StandardCharsets.UTF_8)).isEqualTo("[]");
  }
}
