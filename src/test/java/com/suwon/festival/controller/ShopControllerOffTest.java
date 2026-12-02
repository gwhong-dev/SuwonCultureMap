package com.suwon.festival.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.suwon.festival.entity.Shop;
import com.suwon.festival.repository.ShopRepository;

// 인스타 스위치가 꺼져 있으면 /api/shops 는 빈 목록 (저장된 가게는 그대로)
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ShopControllerOffTest {

  @Autowired
  private WebApplicationContext context;
  @Autowired
  private ShopRepository shopRepository;

  @Test
  void 꺼져_있으면_빈_목록() throws Exception {
    shopRepository.save(Shop.create("suwon_bread", "수원빵집", Shop.KIND_BAKERY, null, 37.28, 127.01,
        LocalDateTime.of(2026, 12, 2, 9, 0)));
    String json = MockMvcBuilders.webAppContextSetup(context).build().perform(get("/api/shops")).andReturn()
        .getResponse().getContentAsString(StandardCharsets.UTF_8);
    assertThat(json).isEqualTo("[]");
  }
}
