package com.suwon.festival.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 가게 인스타 게시물 1개 (V13). 사진 + 원문 링크만 — 캡션은 저장하지 않음 (12/02 결정)
@Entity
@Table(name = "shop_post")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ShopPost {

  public static final int URL_MAX = 1000;
  public static final int PERMALINK_MAX = 500;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "shop_id", nullable = false)
  private Long shopId;

  @Column(name = "media_id", nullable = false, length = 64, unique = true)
  private String mediaId;

  @Column(nullable = false, length = PERMALINK_MAX)
  private String permalink;

  @Column(name = "image_url", length = URL_MAX)
  private String imageUrl; // 받아 둔 사진(/media/insta/{media_id}.jpg) 또는 원래 주소

  @Column(name = "media_type", length = 30)
  private String mediaType;

  @Column(name = "posted_at")
  private LocalDateTime postedAt;

  @Column(name = "fetched_at", nullable = false)
  private LocalDateTime fetchedAt;

  public static ShopPost create(Long shopId, String mediaId, String permalink, String imageUrl, String mediaType,
      LocalDateTime postedAt, LocalDateTime now) {
    ShopPost p = new ShopPost();
    p.shopId = shopId;
    p.mediaId = mediaId;
    p.permalink = permalink;
    p.imageUrl = imageUrl;
    p.mediaType = mediaType;
    p.postedAt = postedAt;
    p.fetchedAt = now;
    return p;
  }

  // 다시 받았을 때: 사진 주소만 새로 (원래 주소는 시간이 지나면 만료)
  public void refresh(String imageUrl, LocalDateTime now) {
    if (imageUrl != null) this.imageUrl = imageUrl;
    this.fetchedAt = now;
  }
}
