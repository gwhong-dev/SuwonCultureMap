package com.suwon.festival.controller;

import java.util.Comparator;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.suwon.festival.entity.Landmark;
import com.suwon.festival.repository.LandmarkRepository;

import lombok.RequiredArgsConstructor;

// 명소 목록 (수원화성 · 화성행궁 시설물, 로그인 불필요, 읽기 전용) — 11/13 결정 docs/decisions/2026-11-13-foundation-api-scope.md ②
// - 메인 지도 '명소' 체크박스를 켜면 이 목록으로 마커를 그림. 좌표 없는 곳(latitude null)도 내려 줌 (화면이 마커만 생략)
// - 75곳 남짓이라 페이지 나누지 않음. 순서: 종류 → 이름
@RestController
@RequiredArgsConstructor
public class LandmarkController {

  private final LandmarkRepository landmarkRepository;

  public record LandmarkResponse(Long id, String name, String kind, Double latitude, Double longitude,
      String history, boolean nonPublic, String imageUrl, String link, String description) {

    static LandmarkResponse from(Landmark l) {
      return new LandmarkResponse(l.getId(), l.getName(), l.getKind(), l.getLatitude(), l.getLongitude(),
          l.getHistory(), l.isNonPublic(), l.getImageUrl(), l.getLink(), l.getDescription());
    }
  }

  @GetMapping(value = "/api/landmarks", produces = "application/json")
  public List<LandmarkResponse> list() {
    return landmarkRepository.findAll().stream()
        .sorted(Comparator.comparing(Landmark::getKind).thenComparing(Landmark::getName))
        .map(LandmarkResponse::from)
        .toList();
  }
}
