package com.suwon.festival.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.suwon.festival.entity.Shop;
import com.suwon.festival.entity.ShopPost;
import com.suwon.festival.repository.ShopPostRepository;
import com.suwon.festival.repository.ShopRepository;

// /api/shops — 인스타 스위치가 켜져 있을 때 가게 + 최근 게시물 (test 프로필, H2)
@SpringBootTest(properties = "instagram.sync.enabled=true")
@ActiveProfiles("test")
@Transactional
class ShopControllerTest {

  @Autowired
  private WebApplicationContext context;
  @Autowired
  private ShopRepository shopRepository;
  @Autowired
  private ShopPostRepository postRepository;

  private MockMvc mockMvc;
  private final LocalDateTime now = LocalDateTime.of(2026, 12, 2, 9, 0);

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
    postRepository.deleteAll();
    shopRepository.deleteAll();
  }

  private String body() throws Exception {
    return mockMvc.perform(get("/api/shops")).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
  }

  @Test
  void 좌표_있는_active_가게만_게시물과_함께() throws Exception {
    Shop bakery = shopRepository.save(Shop.create("suwon_bread", "수원빵집", Shop.KIND_BAKERY, "팔달구", 37.28, 127.01, now));
    shopRepository.save(Shop.create("no_coord", "좌표없음", Shop.KIND_PUB, null, null, null, now));
    Shop off = Shop.create("closed_shop", "닫은가게", Shop.KIND_RESTAURANT, null, 37.2, 127.0, now);
    off.deactivate();
    shopRepository.save(off);
    postRepository.save(ShopPost.create(bakery.getId(), "111", "https://www.instagram.com/p/AAA/",
        "/media/insta/111.jpg", "IMAGE", now.minusDays(1), now));
    postRepository.save(ShopPost.create(bakery.getId(), "222", "https://www.instagram.com/p/BBB/",
        "/media/insta/222.jpg", "IMAGE", now, now));

    String json = body();
    assertThat(json).contains("수원빵집").doesNotContain("좌표없음").doesNotContain("닫은가게");
    assertThat(json.indexOf("/p/BBB/")).isLessThan(json.indexOf("/p/AAA/")); // 새 글 먼저
    assertThat(json).doesNotContain("caption");
  }
}
