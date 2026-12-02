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

// 가게 (V13). 홍경우가 고른 수원 식당 · 술집 · 빵집의 인스타 비즈니스 계정 — 12/02 결정 (PR 본문)
//  - 등록은 마이그레이션 PR 로 행을 넣음. 이 표에 있고 active 인 계정만 Meta API 로 부름
//  - 좌표가 없으면 지도에 안 그림 (목록 API 에선 빠짐)
@Entity
@Table(name = "shop")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Shop {

  public static final String KIND_RESTAURANT = "RESTAURANT"; // 식당
  public static final String KIND_PUB = "PUB";               // 술집
  public static final String KIND_BAKERY = "BAKERY";         // 빵집

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "instagram_username", nullable = false, length = 30, unique = true)
  private String instagramUsername; // @ 없이 소문자

  @Column(nullable = false, length = 100)
  private String name;

  @Column(nullable = false, length = 20)
  private String kind;

  @Column(length = 255)
  private String address;

  private Double latitude;

  private Double longitude;

  @Column(nullable = false)
  private boolean active;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  public static Shop create(String instagramUsername, String name, String kind, String address, Double latitude,
      Double longitude, LocalDateTime now) {
    Shop s = new Shop();
    s.instagramUsername = instagramUsername;
    s.name = name;
    s.kind = kind;
    s.address = address;
    s.latitude = latitude;
    s.longitude = longitude;
    s.active = true;
    s.createdAt = now;
    return s;
  }

  public void deactivate() {
    active = false;
  }

  public boolean hasCoordinates() {
    return latitude != null && longitude != null;
  }
}
