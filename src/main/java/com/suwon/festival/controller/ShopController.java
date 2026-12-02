package com.suwon.festival.controller;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.suwon.festival.entity.Shop;
import com.suwon.festival.entity.ShopPost;
import com.suwon.festival.repository.ShopPostRepository;
import com.suwon.festival.repository.ShopRepository;
import com.suwon.festival.service.instagram.InstagramSwitch;

import lombok.RequiredArgsConstructor;

// 가게 목록 + 최근 인스타 게시물 (로그인 불필요, 읽기 전용) — 12/02 결정 (PR 본문)
// - 메인 지도 '가게' 칩을 켜면 이 목록으로 마커를 그림. 좌표 없는 가게는 빠짐
// - 게시물은 사진 + 원문 링크만 (캡션 X). 인스타 동기화가 꺼져 있으면 빈 목록
@RestController
@RequiredArgsConstructor
public class ShopController {

  static final int POSTS_PER_SHOP = 6;

  private final ShopRepository shopRepository;
  private final ShopPostRepository postRepository;
  private final InstagramSwitch instagramSwitch;

  public record PostResponse(String imageUrl, String permalink, LocalDateTime postedAt) {
    static PostResponse from(ShopPost p) {
      return new PostResponse(p.getImageUrl(), p.getPermalink(), p.getPostedAt());
    }
  }

  public record ShopResponse(Long id, String name, String kind, String address, Double latitude, Double longitude,
      String instagramUsername, List<PostResponse> posts) {
  }

  @GetMapping(value = "/api/shops", produces = "application/json")
  public List<ShopResponse> list() {
    if (!instagramSwitch.isEnabled()) return List.of();
    List<Shop> shops = shopRepository.findByActiveTrueOrderByNameAsc().stream().filter(Shop::hasCoordinates).toList();
    if (shops.isEmpty()) return List.of();
    Map<Long, List<ShopPost>> posts = postRepository
        .findByShopIdInOrderByPostedAtDescIdDesc(shops.stream().map(Shop::getId).toList()).stream()
        .collect(Collectors.groupingBy(ShopPost::getShopId));
    return shops.stream().map(s -> new ShopResponse(s.getId(), s.getName(), s.getKind(), s.getAddress(),
        s.getLatitude(), s.getLongitude(), s.getInstagramUsername(),
        posts.getOrDefault(s.getId(), List.of()).stream().limit(POSTS_PER_SHOP).map(PostResponse::from).toList()))
        .toList();
  }
}
