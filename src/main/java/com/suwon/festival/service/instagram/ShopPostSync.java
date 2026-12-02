package com.suwon.festival.service.instagram;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.suwon.festival.entity.Shop;
import com.suwon.festival.entity.ShopPost;
import com.suwon.festival.repository.ShopPostRepository;
import com.suwon.festival.repository.ShopRepository;
import com.suwon.festival.service.instagram.InstagramFetchException.Kind;

// 가게 인스타 게시물 수집 (12/02 결정 — PR 본문, 11/02 공식 계정만 결정을 대체)
//  - shop 표에 등록된 active 가게(비즈니스 계정)만 Business Discovery 로 부름. 개인 · 인플루언서 계정은 등록하지 않음
//  - 게시물만 (스토리는 Business Discovery 로 안 옴). 사진 + 원문 링크만 저장, 캡션은 저장 안 함
//  - 가게마다 최근 KEEP 개만 남기고 옛 글은 지움
//  - 토큰 · 호출 한도 · 권한 오류면 그 자리에서 멈춤 (다음 동기화에서 다시)
@Service
public class ShopPostSync {

  private static final Logger log = LoggerFactory.getLogger(ShopPostSync.class);
  static final int KEEP = 6;
  private static final Pattern USERNAME = Pattern.compile("^[A-Za-z0-9._]{1,30}$");

  private final ShopRepository shopRepository;
  private final ShopPostRepository postRepository;
  private final InstagramClient client;
  private final InstagramImageStore imageStore;
  private final Clock clock;

  @Autowired
  public ShopPostSync(ShopRepository shopRepository, ShopPostRepository postRepository, InstagramClient client,
      InstagramImageStore imageStore) {
    this(shopRepository, postRepository, client, imageStore, Clock.system(InstagramPostProcessor.KST));
  }

  ShopPostSync(ShopRepository shopRepository, ShopPostRepository postRepository, InstagramClient client,
      InstagramImageStore imageStore, Clock clock) {
    this.shopRepository = shopRepository;
    this.postRepository = postRepository;
    this.client = client;
    this.imageStore = imageStore;
    this.clock = clock;
  }

  // 받은 게시물 수 (새로 + 갱신). 설정이 없으면 0
  @Transactional
  public int sync() {
    if (!client.isConfigured()) return 0;
    int saved = 0;
    for (Shop shop : shopRepository.findByActiveTrueOrderByNameAsc()) {
      String username = shop.getInstagramUsername();
      if (username == null || !USERNAME.matcher(username).matches()) continue;
      List<InstagramPost> posts;
      try {
        posts = client.fetchRecent(username, KEEP);
      } catch (InstagramFetchException e) {
        log.warn("가게 인스타 수집 실패 shop={} kind={}", shop.getId(), e.kind());
        if (stopsAll(e.kind())) break;
        continue;
      }
      saved += save(shop, posts);
      trim(shop.getId());
    }
    return saved;
  }

  static boolean stopsAll(Kind kind) {
    return kind == Kind.TOKEN_INVALID || kind == Kind.RATE_LIMIT || kind == Kind.PERMISSION
        || kind == Kind.NOT_CONFIGURED;
  }

  private int save(Shop shop, List<InstagramPost> posts) {
    LocalDateTime now = LocalDateTime.now(clock);
    int n = 0;
    for (InstagramPost p : posts) {
      if (p == null || p.id() == null || p.permalink() == null) continue;
      if (p.permalink().length() > ShopPost.PERMALINK_MAX) continue;
      String image = p.imageUrl() == null ? null : imageStore.resolve(p.id(), p.imageUrl());
      if (image != null && image.length() > ShopPost.URL_MAX) image = null;
      LocalDateTime postedAt = p.timestamp() == null ? null
          : p.timestamp().atZoneSameInstant(InstagramPostProcessor.KST).toLocalDateTime();
      final String img = image;
      postRepository.findByMediaId(p.id()).ifPresentOrElse(
          existing -> existing.refresh(img, now),
          () -> postRepository.save(ShopPost.create(shop.getId(), p.id(), p.permalink(), img, p.mediaType(),
              postedAt, now)));
      n++;
    }
    return n;
  }

  private void trim(Long shopId) {
    List<ShopPost> all = postRepository.findByShopIdOrderByPostedAtDescIdDesc(shopId);
    if (all.size() > KEEP) postRepository.deleteAll(all.subList(KEEP, all.size()));
  }

  // 인스타 사진 정리 때 남길 media id (InstagramSyncService.cleanupImages)
  public Set<String> imageMediaIds() {
    return postRepository.findImageUrls().stream()
        .map(InstagramImageStore::mediaIdOf).filter(Objects::nonNull).collect(Collectors.toSet());
  }
}
