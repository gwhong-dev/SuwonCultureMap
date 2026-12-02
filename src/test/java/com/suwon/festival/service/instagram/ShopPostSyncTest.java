package com.suwon.festival.service.instagram;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import com.suwon.festival.entity.Shop;
import com.suwon.festival.entity.ShopPost;
import com.suwon.festival.repository.ShopPostRepository;
import com.suwon.festival.repository.ShopRepository;
import com.suwon.festival.service.instagram.InstagramFetchException.Kind;

// 가게 게시물 수집: 등록된 active 가게만, media_id 로 중복 없이, 가게마다 최근 KEEP 개, 토큰 오류면 멈춤
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ShopPostSyncTest {

  @Autowired
  private ShopRepository shopRepository;
  @Autowired
  private ShopPostRepository postRepository;

  private InstagramClient client;
  private ShopPostSync sync;
  private final LocalDateTime now = LocalDateTime.of(2026, 12, 2, 9, 0);

  @BeforeEach
  void setUp() {
    postRepository.deleteAll();
    shopRepository.deleteAll();
    client = mock(InstagramClient.class);
    when(client.isConfigured()).thenReturn(true);
    sync = new ShopPostSync(shopRepository, postRepository, client, InstagramImageStore.disabled());
  }

  private static List<InstagramPost> posts(String prefix, int n) {
    List<InstagramPost> list = new ArrayList<>();
    for (int i = 0; i < n; i++) {
      list.add(new InstagramPost(prefix + i, "캡션은 저장 안 함", "https://www.instagram.com/p/" + prefix + i + "/",
          OffsetDateTime.of(2026, 12, 1, 10, i, 0, 0, ZoneOffset.UTC), "IMAGE", "https://cdn.example/" + i + ".jpg"));
    }
    return list;
  }

  @Test
  void 등록된_가게만_받고_다시_받아도_중복_없음() {
    Shop shop = shopRepository.save(Shop.create("suwon_bread", "수원빵집", Shop.KIND_BAKERY, null, 37.2, 127.0, now));
    Shop off = Shop.create("closed_shop", "닫은가게", Shop.KIND_PUB, null, 37.2, 127.0, now);
    off.deactivate();
    shopRepository.save(off);
    when(client.fetchRecent(eq("suwon_bread"), anyInt())).thenReturn(posts("a", 3));

    assertThat(sync.sync()).isEqualTo(3);
    assertThat(sync.sync()).isEqualTo(3);

    List<ShopPost> saved = postRepository.findByShopIdOrderByPostedAtDescIdDesc(shop.getId());
    assertThat(saved).hasSize(3);
    assertThat(saved.get(0).getMediaId()).isEqualTo("a2"); // 새 글 먼저
    assertThat(saved.get(0).getImageUrl()).isNull(); // 사진 저장소가 꺼져 있으면 행사처럼 사진 없음 (원래 주소는 만료돼서 안 씀)
    verify(client, never()).fetchRecent(eq("closed_shop"), anyInt());
  }

  @Test
  void 가게마다_최근_KEEP_개만_남김() {
    Shop shop = shopRepository.save(Shop.create("suwon_bread", "수원빵집", Shop.KIND_BAKERY, null, 37.2, 127.0, now));
    when(client.fetchRecent(eq("suwon_bread"), anyInt())).thenReturn(posts("b", ShopPostSync.KEEP + 3));

    sync.sync();

    assertThat(postRepository.findByShopIdOrderByPostedAtDescIdDesc(shop.getId())).hasSize(ShopPostSync.KEEP);
  }

  @Test
  void 토큰_오류면_다음_가게도_부르지_않음() {
    shopRepository.save(Shop.create("aaa_shop", "가가게", Shop.KIND_PUB, null, 37.2, 127.0, now));
    shopRepository.save(Shop.create("bbb_shop", "나가게", Shop.KIND_PUB, null, 37.2, 127.0, now));
    when(client.fetchRecent(eq("aaa_shop"), anyInt())).thenThrow(new InstagramFetchException(Kind.TOKEN_INVALID, 190));

    assertThat(sync.sync()).isZero();
    verify(client, never()).fetchRecent(eq("bbb_shop"), anyInt());
  }

  @Test
  void 설정이_없으면_부르지_않음() {
    shopRepository.save(Shop.create("suwon_bread", "수원빵집", Shop.KIND_BAKERY, null, 37.2, 127.0, now));
    when(client.isConfigured()).thenReturn(false);

    assertThat(sync.sync()).isZero();
    verify(client, never()).fetchRecent(eq("suwon_bread"), anyInt());
  }
}
