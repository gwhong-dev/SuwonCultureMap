package com.suwon.festival.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.suwon.festival.entity.Event;
import com.suwon.festival.repository.EventRepository;

// /events/{id} · /sitemap.xml (개선 28번) — test 프로필, H2
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class EventPageControllerTest {

  @Autowired
  private WebApplicationContext context;

  @Autowired
  private EventRepository eventRepository;

  private MockMvc mockMvc;

  private final LocalDate today = LocalDate.now(ZoneId.of("Asia/Seoul"));

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
  }

  private Event save(long idx, String title, LocalDate start, LocalDate end) {
    return eventRepository.save(Event.builder()
        .idx(idx).title(title).category("공연")
        .latitude(37.28).longitude(127.01)
        .info("장소: 수원SK아트리움").pubDate(LocalDateTime.of(2026, 10, 1, 0, 0))
        .startDate(start).endDate(end)
        .build());
  }

  @Test
  void 행사_페이지는_200_HTML_에_그_행사_head_를_채움() throws Exception {
    Event e = save(928001L, "수원 겨울 음악회", today.plusDays(3), today.plusDays(3));

    mockMvc.perform(get("/events/" + e.getId()))
        .andExpect(status().isOk())
        .andExpect(header().string("Content-Type", containsString("text/html")))
        .andExpect(header().string("Cache-Control", containsString("no-cache")))
        .andExpect(content().string(containsString("<title>수원 겨울 음악회 - 수원바이블 · 수원 문화지도</title>")))
        .andExpect(content().string(containsString("href=\"https://suwonbible.com/events/" + e.getId() + "\"")))
        .andExpect(content().string(containsString("application/ld+json")));
  }

  @Test
  void 합쳐져_숨은_행사는_대표_행사_주소로_302_저장_안_함() throws Exception {
    Event rep = save(928002L, "대표 행사", today, today);
    Event hidden = save(928003L, "숨은 행사", today, today);
    hidden.mergeInto(rep.getId());
    eventRepository.flush();

    mockMvc.perform(get("/events/" + hidden.getId()))
        .andExpect(status().isFound())
        .andExpect(header().string("Location", "/events/" + rep.getId()))
        // 합치기는 동기화마다 바뀔 수 있어 브라우저가 이 이동을 기억하면 안 됨
        .andExpect(header().string("Cache-Control", containsString("no-cache")));
  }

  @Test
  void 없는_행사는_404_지만_첫_화면을_보여주고_검색엔진엔_안_올림() throws Exception {
    mockMvc.perform(get("/events/987654321"))
        .andExpect(status().isNotFound())
        .andExpect(content().string(containsString("<meta name=\"robots\" content=\"noindex\" />")))
        .andExpect(content().string(containsString("<script src=\"/js/index.js\"></script>")));
  }

  @Test
  void 인스타_스위치가_꺼지면_인스타_행사_페이지도_404() throws Exception {
    // test 프로필은 instagram.sync.enabled=false → 인스타 행사는 목록 · 페이지 모두 숨김
    Event insta = eventRepository.save(Event.builder()
        .idx(928021L).title("인스타 행사").category("공연")
        .latitude(37.28).longitude(127.01).pubDate(LocalDateTime.of(2026, 10, 1, 0, 0))
        .startDate(today).endDate(today)
        .source(Event.SOURCE_INSTAGRAM).sourceKey("928021")
        .build());

    mockMvc.perform(get("/events/" + insta.getId()))
        .andExpect(status().isNotFound())
        .andExpect(content().string(not(containsString("인스타 행사"))));
  }

  @Test
  void 숫자가_아닌_번호는_행사_페이지로_받지_않음() throws Exception {
    mockMvc.perform(get("/events/abc")).andExpect(status().isNotFound());
  }

  @Test
  void 사이트맵은_공개_화면과_끝나지_않은_행사만_담음() throws Exception {
    Event upcoming = save(928011L, "다음 주 행사", today.plusDays(7), today.plusDays(9));
    Event ongoing = save(928012L, "진행 중 행사", today.minusDays(2), today);
    Event past = save(928013L, "지난 행사", today.minusDays(10), today.minusDays(1));
    Event unknown = save(928014L, "날짜 모름", null, null);
    Event hidden = save(928015L, "합쳐진 행사", today, today.plusDays(1));
    hidden.mergeInto(upcoming.getId());
    eventRepository.flush();

    mockMvc.perform(get("/sitemap.xml"))
        .andExpect(status().isOk())
        .andExpect(header().string("Content-Type", containsString("xml")))
        .andExpect(content().string(containsString("http://www.sitemaps.org/schemas/sitemap/0.9")))
        .andExpect(content().string(containsString("<loc>https://suwonbible.com/</loc>")))
        .andExpect(content().string(containsString("<loc>https://suwonbible.com/about.html</loc>")))
        .andExpect(content().string(containsString("<loc>https://suwonbible.com/privacy.html</loc>")))
        .andExpect(content().string(containsString("<loc>https://suwonbible.com/events/" + upcoming.getId() + "</loc>")))
        .andExpect(content().string(containsString("<loc>https://suwonbible.com/events/" + ongoing.getId() + "</loc>")))
        .andExpect(content().string(not(containsString("/events/" + past.getId() + "<"))))
        .andExpect(content().string(not(containsString("/events/" + unknown.getId() + "<"))))
        .andExpect(content().string(not(containsString("/events/" + hidden.getId() + "<"))))
        .andExpect(content().string(not(containsString("?event="))))
        .andExpect(content().string(not(containsString("login.html"))));
  }
}
