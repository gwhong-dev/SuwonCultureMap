package com.suwon.festival.service.page;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.suwon.festival.entity.Event;
import com.suwon.festival.repository.EventRepository;
import com.suwon.festival.service.instagram.InstagramSwitch;

import lombok.RequiredArgsConstructor;

// 행사별 페이지 (/events/{id}) · 사이트맵에 넣을 행사 고르기
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EventPageService {

  private static final ZoneId KST = ZoneId.of("Asia/Seoul");

  private final EventRepository eventRepository;
  private final InstagramSwitch instagramSwitch;
  private final EventPageRenderer renderer;

  // 결과: 그 행사 페이지(200) · 대표 행사로 보냄(301, 합쳐져 숨은 행) · 없음(404, 첫 화면 + noindex)
  public sealed interface Result permits Page, Moved, Missing {
  }

  public record Page(String html) implements Result {
  }

  public record Moved(long targetId) implements Result {
  }

  public record Missing(String html) implements Result {
  }

  public Result find(long id) {
    Optional<Event> found = eventRepository.findById(id).filter(instagramSwitch::isVisible);
    if (found.isEmpty()) return new Missing(renderer.notFound());
    Event event = found.get();
    // 같은 행사를 합쳐 숨긴 행 → 화면에 보이는 대표 행사 주소로 (옛 공유 링크도 이어지게)
    if (event.getMergedIntoId() != null) return new Moved(event.getMergedIntoId());
    return new Page(renderer.render(event));
  }

  // 사이트맵에 넣을 행사: 화면에 보이는 행사 중 끝나지 않은 것(진행 중 + 예정). 지난 행사 · 날짜 모름은 뺌
  public List<Long> sitemapEventIds() {
    LocalDate today = LocalDate.now(KST);
    return eventRepository.findByMergedIntoIdIsNull().stream()
        .filter(instagramSwitch::isVisible)
        .filter(e -> {
          LocalDate last = e.getEndDate() != null ? e.getEndDate() : e.getStartDate();
          return last != null && !last.isBefore(today);
        })
        .map(Event::getId)
        .sorted(Comparator.naturalOrder())
        .toList();
  }
}
