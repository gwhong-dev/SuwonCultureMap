package com.suwon.festival.service.transit;

import java.math.BigInteger;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.suwon.festival.service.transit.GbisStationClient.Route;
import com.suwon.festival.service.transit.GbisStationClient.Station;
import com.suwon.festival.service.transit.KakaoSubwayClient.SubwayPlace;

import lombok.extern.slf4j.Slf4j;

// 오시는 길: 장소 좌표 → 가까운 버스 정류장 2~3곳(버스 번호) + 가까운 역 (설계 docs/transit-directions.md 3 · 4번)
// - 정류장: 같은 이름(길 건너 양쪽 등)은 한 곳으로 합침 → 거리는 가장 가까운 쪽, 버스 번호는 합집합
// - 캐시: 좌표 소수 4자리(약 10m) 반올림을 키로, 메모리에 저장 (재시작하면 비움)
//   버스 = 성공 24시간 (경기도 개발계정 하루 1,000회 한도), 역 = 1시간 (카카오 결과 저장 허용 문구 확인 전, 설계 6번)
//   실패(키 오류 · 시간 초과)는 10분만 기억해 같은 장소를 계속 다시 부르지 않음
// - 키가 없거나 외부 호출이 실패하면 그 칸만 빈 목록 → 화면이 조용히 숨김
// - subwayChecked: 역 검색이 실제로 끝났는가 (true + 빈 목록 = 1.5km 안에 정말 역이 없음 → 화면이 "근처 지하철역 없음" 줄)
//   실패(키 없음 · 오류 · 시간 초과)는 false → 화면이 역 칸을 숨김 (docs/design/2026-11-13-transit-next.md ③)
@Slf4j
@Service
public class NearbyTransitService {

  static final int MAX_STOPS = 3;              // 정류장 2~3곳
  static final int MAX_STATIONS_PER_STOP = 2;  // 같은 이름 정류소 중 경유노선을 부를 수 (길 건너 양쪽) → 장소 1곳 최대 1 + 6회
  static final int MAX_SUBWAYS = 2;            // 역 1~2곳
  static final int WALK_METERS_PER_MINUTE = 67; // 시속 약 4km, 직선거리 기준 추정

  static final Duration BUS_TTL = Duration.ofHours(24);
  static final Duration SUBWAY_TTL = Duration.ofHours(1);
  static final Duration FAIL_TTL = Duration.ofMinutes(10);
  static final int CACHE_CLEAN_SIZE = 500; // 이 수를 넘으면 저장할 때 만료된 것을 치움
  // 경기도 개발계정 하루 1,000회 중 800회까지만 (장소 1곳 = 최대 1 + 3 × 2 = 7회를 미리 잡음, 날짜는 한국 시간)
  // → 재시작으로 캐시가 비거나 행사 번호를 차례로 긁어도 한도를 다 쓰지 않음. 넘으면 버스 칸만 숨김
  static final int DAILY_CALL_LIMIT = 800;
  static final int CALLS_PER_PLACE = 1 + MAX_STOPS * MAX_STATIONS_PER_STOP;
  private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");

  private static final String RESERVED = "(예약)";
  private static final Pattern LEADING_NUMBER = Pattern.compile("^(\\d+)");

  // 정류장 하나 (같은 이름 합친 결과). distanceMeters = 가장 가까운 정류소 거리
  // latitude · longitude = 가장 가까운 정류소 좌표 (상세 작은 지도의 정류장 마커, 12/02)
  public record BusStop(String name, int distanceMeters, int walkMinutes, List<String> routes,
      Double latitude, Double longitude) {
    public BusStop(String name, int distanceMeters, int walkMinutes, List<String> routes) {
      this(name, distanceMeters, walkMinutes, routes, null, null);
    }
  }

  // 역 하나. lines = 호선 (카카오 장소명 "수원역 1호선" → 1호선)
  // latitude · longitude = 가장 가까운 출입 지점(카카오 장소) 좌표, 없으면 null
  public record Subway(String name, List<String> lines, int distanceMeters, Double latitude, Double longitude) {
    public Subway(String name, List<String> lines, int distanceMeters) {
      this(name, lines, distanceMeters, null, null);
    }
  }

  public record NearbyTransit(List<BusStop> busStops, List<Subway> subways, boolean subwayChecked) {
    public static final NearbyTransit EMPTY = new NearbyTransit(List.of(), List.of(), false);
  }

  // 역 검색 결과 + 검색이 끝났는지 (실패면 checked = false)
  record SubwayLookup(List<Subway> subways, boolean checked) {
    static final SubwayLookup FAILED = new SubwayLookup(List.of(), false);
  }

  private final GbisStationClient gbis;
  private final KakaoSubwayClient kakao;
  private final Clock clock;
  private final TtlCache<List<BusStop>> busCache = new TtlCache<>();
  private final TtlCache<SubwayLookup> subwayCache = new TtlCache<>();
  private final int dailyCallLimit;
  private LocalDate budgetDay;  // budget* 는 reserveCalls 안에서만 (synchronized)
  private int budgetUsed;

  @Autowired
  public NearbyTransitService(GbisStationClient gbis, KakaoSubwayClient kakao) {
    this(gbis, kakao, Clock.systemUTC(), DAILY_CALL_LIMIT);
  }

  NearbyTransitService(GbisStationClient gbis, KakaoSubwayClient kakao, Clock clock) {
    this(gbis, kakao, clock, DAILY_CALL_LIMIT);
  }

  NearbyTransitService(GbisStationClient gbis, KakaoSubwayClient kakao, Clock clock, int dailyCallLimit) {
    this.gbis = gbis;
    this.kakao = kakao;
    this.clock = clock;
    this.dailyCallLimit = dailyCallLimit;
  }

  // 오늘 호출 몫을 미리 잡음. 모자라면 false (다음 날 0 부터)
  private synchronized boolean reserveCalls(int calls) {
    LocalDate today = LocalDate.ofInstant(clock.instant(), KOREA);
    if (!today.equals(budgetDay)) {
      budgetDay = today;
      budgetUsed = 0;
    }
    if (budgetUsed + calls > dailyCallLimit) return false;
    budgetUsed += calls;
    return true;
  }

  public NearbyTransit find(double latitude, double longitude) {
    if (!Double.isFinite(latitude) || !Double.isFinite(longitude)) return NearbyTransit.EMPTY;
    String key = cacheKey(latitude, longitude);
    List<BusStop> stops = busCache.get(key, clock.instant(), () -> loadBusStops(latitude, longitude));
    SubwayLookup subways = subwayCache.get(key, clock.instant(), () -> loadSubways(latitude, longitude));
    return new NearbyTransit(stops, subways.subways(), subways.checked());
  }

  // 좌표 소수 4자리(위도 약 11m · 경도 약 9m) 반올림
  static String cacheKey(double latitude, double longitude) {
    return String.format(Locale.ROOT, "%.4f,%.4f", latitude, longitude);
  }

  // ----- 버스 -----

  private Cached<List<BusStop>> loadBusStops(double latitude, double longitude) {
    if (!gbis.isConfigured()) return new Cached<>(List.of(), FAIL_TTL); // 키를 나중에 넣어도 10분 안에 반영
    if (!reserveCalls(CALLS_PER_PLACE)) {
      log.warn("오시는 길 버스 정보: 오늘 경기도 API 호출 상한({}회) 도달 → 버스 칸 숨김", dailyCallLimit);
      return new Cached<>(List.of(), FAIL_TTL);
    }
    try {
      List<StopGroup> groups = groupByName(gbis.findAround(latitude, longitude));
      List<BusStop> stops = new ArrayList<>();
      for (StopGroup g : groups.subList(0, Math.min(MAX_STOPS, groups.size()))) {
        List<String> names = new ArrayList<>();
        for (Station s : g.stations.subList(0, Math.min(MAX_STATIONS_PER_STOP, g.stations.size()))) {
          for (Route r : gbis.findViaRoutes(s.stationId())) names.add(r.name());
        }
        Station nearest = g.stations.get(0);
        stops.add(new BusStop(g.name, g.distanceMeters(), walkMinutes(g.distanceMeters()), routeNames(names),
            coord(nearest.latitude()), coord(nearest.longitude())));
      }
      return new Cached<>(List.copyOf(stops), BUS_TTL);
    } catch (RuntimeException e) {
      // GbisException 메시지에는 키 · 주소가 없음 (GbisStationClient 참고). 그 밖의 예외는 종류만 남김
      String why = e instanceof GbisException ? e.getMessage() : e.getClass().getSimpleName();
      log.warn("오시는 길 버스 정보 실패 ({}): {}", cacheKey(latitude, longitude), why);
      return new Cached<>(List.of(), FAIL_TTL);
    }
  }

  // 같은 이름 정류소 묶음 (가까운 순 유지). 이름이 빈 정류소는 버림
  static List<StopGroup> groupByName(List<Station> stations) {
    Map<String, StopGroup> byName = new LinkedHashMap<>();
    List<Station> sorted = new ArrayList<>(stations);
    sorted.sort(Comparator.comparingInt(Station::distanceMeters));
    for (Station s : sorted) {
      String name = s.name() == null ? "" : s.name().strip();
      if (name.isEmpty()) continue;
      byName.computeIfAbsent(name, StopGroup::new).stations.add(s);
    }
    return new ArrayList<>(byName.values());
  }

  static final class StopGroup {
    final String name;
    final List<Station> stations = new ArrayList<>(); // 가까운 순

    StopGroup(String name) {
      this.name = name;
    }

    int distanceMeters() {
      return stations.get(0).distanceMeters();
    }
  }

  // 버스 번호: 빈 값 · 중복 제거, "1007(예약)" 은 "1007" 이 이미 있으면 뺌, 번호 순(숫자 먼저)
  static List<String> routeNames(List<String> raw) {
    Set<String> names = new LinkedHashSet<>();
    for (String n : raw) {
      if (n != null && !n.isBlank()) names.add(n.strip());
    }
    names.removeIf(n -> n.endsWith(RESERVED) && names.contains(n.substring(0, n.length() - RESERVED.length()).strip()));
    List<String> result = new ArrayList<>(names);
    result.sort(NearbyTransitService::compareRouteNames);
    return List.copyOf(result);
  }

  // 앞 숫자가 있으면 숫자 크기로 (2 < 13 < 60-1 < 700-2), 숫자 없는 이름(마을 · 영문)은 뒤로
  static int compareRouteNames(String a, String b) {
    Matcher ma = LEADING_NUMBER.matcher(a);
    Matcher mb = LEADING_NUMBER.matcher(b);
    boolean na = ma.find();
    boolean nb = mb.find();
    if (na != nb) return na ? -1 : 1;
    if (na) {
      int c = new BigInteger(ma.group(1)).compareTo(new BigInteger(mb.group(1)));
      if (c != 0) return c;
    }
    return a.compareTo(b);
  }

  // 경기도 응답에 좌표가 없으면 0 으로 읽힘 → null (마커만 빠짐)
  static Double coord(double v) {
    return v == 0 || !Double.isFinite(v) ? null : v;
  }

  static int walkMinutes(int distanceMeters) {
    return Math.max(1, (int) Math.ceil(distanceMeters / (double) WALK_METERS_PER_MINUTE));
  }

  // ----- 역 -----

  private Cached<SubwayLookup> loadSubways(double latitude, double longitude) {
    if (!kakao.isConfigured()) return new Cached<>(SubwayLookup.FAILED, FAIL_TTL);
    try {
      return new Cached<>(new SubwayLookup(groupSubways(kakao.findAround(latitude, longitude)), true), SUBWAY_TTL);
    } catch (RuntimeException e) {
      log.warn("오시는 길 역 정보 실패 ({}): {}", cacheKey(latitude, longitude), e.getMessage());
      return new Cached<>(SubwayLookup.FAILED, FAIL_TTL);
    }
  }

  // "수원역 1호선" · "수원역 수인분당선" → 수원역 [1호선, 수인분당선]. 가까운 순 최대 2곳
  static List<Subway> groupSubways(List<SubwayPlace> places) {
    Map<String, List<String>> lines = new LinkedHashMap<>();
    Map<String, Integer> distance = new LinkedHashMap<>();
    Map<String, SubwayPlace> nearest = new LinkedHashMap<>();
    List<SubwayPlace> sorted = new ArrayList<>(places);
    sorted.sort(Comparator.comparingInt(SubwayPlace::distanceMeters));
    for (SubwayPlace p : sorted) {
      String full = p.placeName().strip();
      int space = full.indexOf(' ');
      String name = space > 0 ? full.substring(0, space) : full;
      String line = space > 0 ? full.substring(space + 1).strip() : "";
      List<String> l = lines.computeIfAbsent(name, k -> new ArrayList<>());
      if (!line.isEmpty() && !l.contains(line)) l.add(line);
      distance.putIfAbsent(name, p.distanceMeters());
      nearest.putIfAbsent(name, p);
    }
    List<Subway> result = new ArrayList<>();
    for (Map.Entry<String, List<String>> e : lines.entrySet()) {
      if (result.size() == MAX_SUBWAYS) break;
      SubwayPlace p = nearest.get(e.getKey());
      result.add(new Subway(e.getKey(), List.copyOf(e.getValue()), distance.get(e.getKey()), p.latitude(), p.longitude()));
    }
    return List.copyOf(result);
  }

  // ----- 캐시 -----

  record Cached<T>(T value, Duration ttl) {
  }

  private record Entry<T>(T value, Instant expiresAt) {
  }

  // 키별 값 + 만료 시각. 같은 키를 동시에 처음 부르면 외부 호출이 두 번 날 수 있음 (장소 수가 적어 감수)
  static final class TtlCache<T> {
    private final Map<String, Entry<T>> map = new ConcurrentHashMap<>();

    T get(String key, Instant now, Supplier<Cached<T>> loader) {
      Entry<T> hit = map.get(key);
      if (hit != null && now.isBefore(hit.expiresAt())) return hit.value();
      Cached<T> loaded = loader.get();
      if (map.size() >= CACHE_CLEAN_SIZE) map.values().removeIf(e -> !now.isBefore(e.expiresAt()));
      map.put(key, new Entry<>(loaded.value(), now.plus(loaded.ttl())));
      return loaded.value();
    }

    int size() {
      return map.size();
    }
  }
}
