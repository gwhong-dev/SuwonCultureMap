# 빈 지도를 채우고, 검색에 걸리게 하라

> **11/26 딥 서치 보고서 원문** (작업 트리에서 옮겨 둠). 할 일 상태는 [docs/todo.md](../todo.md) 에서 본다.
> **11/27 정정**: 1번(지난 행사 숨김)과 2번(클러스터링)은 화면 코드를 덜 읽어서 생긴 제안이다. 화면은 이미 지난 행사를 숨기고(`js/index.js:437-439`, 11/13 P2), 지도에는 진행 중 · 예정 행사 30건 · 마커 17개만 찍힌다(같은 장소는 이미 마커 1개). 아래 "마커 153개" · "지난 행사 127건" 은 API 응답 기준이다. → 1번은 뺐고, 2번은 명소 ② 와 같이 한다 (12/1 사용자 결정).

**결론부터 말하면 가장 먼저 할 일은 새 기능이 아니라 "지금 볼 것"을 늘리고 "밖에서 찾을 수 있게" 하는 것입니다.** 수원 문화지도는 찾기 → 보기 → 저장 · 공유 · 가기 흐름이 이미 갖춰져 있습니다. 무료 칩, `.ics` · 구글 캘린더 추가, 카카오톡 공유, 주말 필터, 길찾기, 주변 정류장 · 역, 스켈레톤 로딩, 최근 본 행사, 찜 알림(화면 안)이 모두 있습니다. 그런데 운영 데이터를 재 보면 **153건 중 127건이 이미 끝난 행사이고, 오늘 진행 중인 행사는 약 6건(계산값)** 입니다 ([/api/events](https://suwonbible.com/api/events)). 반면 **명소 75곳은 DB 에 있는데 화면이 없습니다**. 밖에서 들어오는 길도 막혀 있습니다. `robots.txt` · `sitemap.xml` 은 404 이고, 모든 행사 주소(`?event=`)가 똑같은 HTML 을 돌려줘서 검색엔진과 카톡 외 메신저가 행사 정보를 못 읽습니다 ([robots.txt](https://suwonbible.com/robots.txt), [?event=1](https://suwonbible.com/?event=1)). 그래서 순서는 이렇게 잡았습니다. **① 지난 행사 정리 · 마커 묶기 · 검색 기본 파일처럼 작고 바로 효과가 보이는 일 → ② 명소 화면 같은 콘텐츠 늘리기 → ③ 행사별 페이지 · 서비스 워커(PWA) 같은 기술 기반 → ④ 웹 푸시처럼 사용자 결정이나 큰 공수가 필요한 일.** 아래 표는 모두 37개 항목이고, 항목마다 무엇 · 왜 · 공수 · 예상 등급 · 시안 필요 여부를 적었습니다.

> **표 읽는 법**
> - **공수**: 소 = 반나절~1일 · 중 = 2~5일 · 대 = 1주 이상 (1인 개발 추정)
> - **등급**: CLAUDE.md 경로 규칙. **L** = `security/` · `config/` · `entity/` · `db/migration/` · `application*.properties` · `Dockerfile` · `deploy/` · `.github/` / **M** = 그 밖의 `src/main/java` · static HTML · CSS · JS / **S** = 문구 · 문서 · 시험만
> - **🎨** = 화면이 바뀌므로 Claude Design 시안 먼저 (4-2), **🔧 개선** = 이미 있는 기능을 다듬는 것
> - 근거의 코드 위치는 저장소 기준 경로, 숫자는 2026-11-24 운영 실측

## 진행 중 6건, 지난 행사 127건 — 지금 가장 큰 구멍은 "볼 것"이 적다는 점

현재 상태를 짧게 정리하면 이렇습니다. 지도에는 마커 153개가 클러스터링(가까운 마커를 숫자 원 하나로 묶기) 없이 찍히는데, **그중 90개가 팔달구에 몰려 있습니다** ([/api/events](https://suwonbible.com/api/events), 코드 `index.html:526` 에 `libraries=clusterer` 없음). `/api/events` 는 2025년에 끝난 행사 23건까지 걸러내지 않고 다 보냅니다 (`EventService.java:34`). 카카오맵은 2026년 축제 지도마다 **"진행 상태 · 날짜 필터 + 운영 기간 표시"** 를 넣었습니다 ([카카오 보도자료](https://www.kakaocorp.com/page/detail/12044)). 행사 지도에서 지난 행사를 숨기는 것이 이제 기본 기대치라는 뜻입니다. 대한민국 구석구석 리뷰에서도 "오래된 정보가 정리돼 좋다"처럼 **정보가 최신인지를 평가 기준으로 삼았습니다** ([App Store](https://apps.apple.com/kr/app/id417340980)).

이미 있는 것은 새 기능으로 세지 않았습니다. 무료 칩 · 구 필터 · 이번 주말 필터 · 캘린더 추가 · 카톡 공유 · 길찾기 · 주변 교통 · 최근 본 · 찜 알림은 코드에 있습니다 (`js/index.js:468-543`, `route-links.js`, `favorite-alerts.js`). 이 중 다듬을 만한 것만 **🔧 개선** 으로 표시했습니다.

### ① 바로 할 만한 것 — 작고 효과가 큼

| # | 무엇 | 왜 (근거) | 공수 | 등급 | 시안 |
|---|---|---|---|---|---|
| 1 | **지난 행사 기본 숨김** — 화면 기본값을 "진행 중 + 예정"으로, `/api/events` 에 기간 조건(예: 종료 뒤 N일까지) 추가 | 153건 중 127건 종료, 2025년 종료 23건도 내려옴. 카카오맵 축제 지도의 진행 상태 필터가 본보기 ([카카오](https://www.kakaocorp.com/page/detail/12044)). 달력에서 지난 날짜를 고르는 기능과 부딪히지 않게 설계해야 함 | 소~중 | M | 🎨 (목록 · 지도에 보이는 내용이 바뀜) |
| 2 | **마커 클러스터링** — SDK 주소에 `libraries=clusterer`, `MarkerClusterer` + 마커 객체 재사용 | 팔달구 90건이 겹침. 카카오 공식 샘플이 있어 코드가 적음 ([카카오맵 샘플](https://apis.map.kakao.com/web/sample/chickenClusterer/)). 지금 쓰는 CustomOverlay 는 클러스터러가 묶지 못해 따로 처리해야 함 ([DevTalk](https://devtalk.kakao.com/t/topic/128779)) | 소 | M | 🎨 (묶음 원 모양) |
| 3 | **`robots.txt` + 동적 `sitemap.xml`** (`lastmod` = 행사 갱신 시각) | 둘 다 지금 404 ([robots](https://suwonbible.com/robots.txt), [sitemap](https://suwonbible.com/sitemap.xml)). 네이버 서치어드바이저는 색인이 느려 사이트맵 제출이 중요함 (비공식 안내 — [inblog](https://inblog.ai/ko/docs/seo-tutorial-domain-setup/registering-with-naver-search-advisor)) | 소 | M | — |
| 4 | **네이버 서치어드바이저 · 구글 서치콘솔 등록** — 소유 확인 메타태그 1줄 | 코드 변경은 거의 없음. 계정 로그인은 사용자가 해야 함 | 소 | M (HTML 메타) | — |
| 5 | **목록 썸네일 `alt` 넣기** — 제목을 넣거나, 카드 글자와 겹치면 `alt=""` 로 장식 처리 | `<img class="event-thumb">` 에 `alt` 속성 자체가 없음 (`js/index.js:957`) | 소 | M | — |
| 6 | **이미지 기본기** — `width`/`height` 지정, 첫 카드 `fetchpriority="high"`, `loading="lazy"` 확대 | 지금 lazy 는 4곳뿐. 크기를 지정하면 CLS(화면 밀림)를 막음 ([web.dev Vitals](https://web.dev/articles/vitals)) | 소 | M | — |
| 7 | **포스터 썸네일(축소본)** — 서버에서 폭 400px 안팎 WebP 로 만들어 카드에 사용 | 125건이 재단 원본 그대로이고 예시 1장이 **291,895B** ([원본](https://www.swcf.or.kr/_File/event/photos/photos_1792628923_0.jpg)). 모바일 데이터에서 가장 무거운 부분. 재단 이미지를 다시 가공해도 되는지 먼저 확인해야 함 | 중 | M (저장 칸 · 경로 설정을 바꾸면 **L**) | — |
| 8 | **`/api/events` 에 `ETag`** (`ShallowEtagHeaderFilter`) — 바뀌지 않았으면 304 | 응답 144KB(gzip 23KB)인데 캐시 헤더가 없음 ([/api/events](https://suwonbible.com/api/events)) | 소 | **L** (`config/`) | — |
| 9 | **언어 파일은 고른 언어만 받기** | i18n 4벌 62,889B 를 언어와 관계없이 동기로 모두 받음 (`index.html:29-32`) | 소~중 | M | — |
| 10 | **문의처 전화 링크** — `contact` 의 전화번호를 `tel:` 로 | 116건에 문의처가 있는데 글자로만 보임 (static 안 `tel:` 0건, 이번에 grep 으로 확인) | 소 | M | 🎨 (가벼움, 링크 모양) |
| 11 | 🔧 **manifest 아이콘 `any` · `maskable` 따로 두기** | 지금은 `"any maskable"` 한 줄로 묶여 있음. PROGRESS 에 남은 일로 적혀 있음 (`brand/manifest.json`) | 소 | M | — |
| 12 | 🔧 **분류 '스포츠' · '교육' 처리 확인** | 운영 데이터에 5건이 있는데 화면 분류 슬러그에는 없음 (`js/index.js:1945`). 화면에 어떻게 보이는지 확인되지 않음 | 소 | M | 결과에 따라 |
| 13 | **"지도 건너뛰기 / 본문 바로가기" 링크** | 건너뛰기 링크가 없음 (`index.html`). 키보드 사용자가 지도 안에 갇힘 | 소 | M | — (포커스될 때만 보임) |
| 14 | **응답 헤더 `Content-Language: en-US` 바로잡기** | `<html lang="ko">` 인데 헤더는 en-US. Spring 기본값으로 보임 ([운영 헤더](https://suwonbible.com/)) | 소 | **L** (필터 · 설정) | — |

> 💡 8 · 14 는 L 이라 따로 PR 을 내면 손이 많이 갑니다. ②의 "내 주변"(Permissions-Policy 변경, `security/`)과 **L PR 하나로 묶는 것**을 권합니다.

## 명소 75곳이 DB 에만 있다 — 콘텐츠를 늘리는 가장 빠른 길

진행 중 행사가 한 자릿수면 홈과 지도가 비어 보입니다. 명소 75곳은 동기화까지 끝났지만 **controller 에 landmark 경로가 하나도 없습니다** (`entity/Landmark.java`, `controller/`). API 와 화면만 만들면 지도의 볼거리가 바로 1.5배가 됩니다. 수원시 공식 앱 '터치수원'은 관광지 · 예약 · AR 중심이고 **재단 행사 일정을 지도에 모아 보여 주지 않습니다** ([수원시 터치수원 안내](https://www.suwon.go.kr/sw-www/sw-visitsuwon/sw-visitsuwon-04/sw-visitsuwon-04-03.jsp)). "행사 + 명소를 한 지도에"라는 자리는 비어 있는 셈입니다.

나머지 기능은 해외 · 국내 서비스에서 반복해서 보이는 것을 골랐습니다. Baymard 사용자 시험에서는 **지도를 확대해 지역을 좁힌 뒤 목록으로 돌아왔을 때 좁힌 지역이 반영되지 않으면 사용자가 혼란스러워했습니다** ([Baymard](https://baymard.com/blog/accommodations-split-view)). Airbnb 는 덜 중요한 결과를 작은 "미니 핀"으로 바꿨고, 미니 핀의 **클릭률이 일반 핀보다 약 8배 낮았다**고 밝혔습니다 ([Airbnb Tech](https://airbnb.tech/?p=683)). 중요한 것만 크게 보여 주는 방식이 실제로 시선을 나눈다는 근거입니다.

### ② 기능 추가

| # | 무엇 | 왜 (근거) | 공수 | 등급 | 시안 |
|---|---|---|---|---|---|
| 15 | **명소 화면** — `GET /api/landmarks` + 지도 레이어(행사와 다른 마커) + 명소 상세 | 75곳이 DB 에 있는데 화면이 없음. PROGRESS "② 명소 화면"이 다음 단계 (`docs/decisions/2026-11-13-foundation-api-scope.md`) | 중 | M (엔티티를 고치면 **L**) | 🎨 |
| 16 | **상설 프로그램 '상설' 배지 / 필터** (무예24기 시범공연 · 요즘행궁 스탬프 투어 · 수원행차) | 어디에 보일지가 결정 문서에 미정으로 남아 있음. 행사가 적은 날에도 "늘 볼 수 있는 것"을 채워 줌 | 소 | M | 🎨 |
| 17 | 🔧 **오늘 · 이번 주말 바로가기를 한 번에** — 모바일 홈 · 목록 위 프리셋 칩 "오늘 · 내일 · 이번 주말" | PC 는 날짜 select 에 "이번 주말"이 있지만 모바일은 달력을 거쳐야 함. 서울문화포털 '오늘의 행사' ([서울 미디어허브](https://mediahub.seoul.go.kr/archives/2001584)), 구글 행사 검색의 날짜 선택지 ([TechCrunch 2017](https://techcrunch.com/2017/05/10/google-search-will-now-help-you-find-nearby-events/?ncid=rss)) | 소 | M | 🎨 |
| 18 | **"진행 중"은 큰 핀, 나머지는 작은 점** | Airbnb 미니 핀 클릭률 약 8배 차이 ([Airbnb Tech](https://airbnb.tech/?p=683)). 1번(지난 행사 숨김)과 함께 하면 효과가 큼 | 소~중 | M | 🎨 |
| 19 | **지도를 움직이면 카드 줄이 화면 안 행사로 바뀜** (또는 "이 지역에서 다시 찾기" 버튼) — 카카오 `idle` + `getBounds()` | Baymard: 지도에서 좁힌 범위가 목록에 반영되지 않으면 혼란 ([Baymard](https://baymard.com/blog/accommodations-split-view)) | 중 | M | 🎨 |
| 20 | 🔧 **PC 공유 단추 + PC 상세를 주소에 기록** | 공유 단추가 모바일 상세에만 있어서 PC 에서는 공유 링크를 만들 길이 없음 (PROGRESS Q4 #256). 28번(행사별 페이지)과 같은 뿌리 | 소 | M | 🎨 |
| 21 | **"예매하기" 버튼** — 재단 공연의 NOL 티켓 · SK아트리움 예매 링크 | 재단 공연 예매는 외부 사이트에서 함 ([경기일보](https://kyeonggi.com/article/20260413580134)). 지금은 "원문 링크"만 있음. **예매 URL 이 API 데이터에 있는지 먼저 확인 필요** | 중 | M (새 칸이 필요하면 **L**) | 🎨 |
| 22 | **내 주변 행사 · 가까운 순** — 버튼을 눌렀을 때만 위치 권한 요청, 좌표는 **브라우저 안에서만** 거리 계산 | 서울문화포털 3/5/10km 반경 ([서울 미디어허브](https://mediahub.seoul.go.kr/archives/2001584)), 구석구석 GPS 주변 ([App Store](https://apps.apple.com/kr/app/id417340980)). **먼저 `SecurityHeadersFilter` 의 `geolocation=()` 를 `geolocation=(self)` 로 바꿔야 함** (`security/SecurityHeadersFilter.java:27,58`). 위치정보법 신고 대상인지 해석이 엇갈림 (아래 불확실 표) | 중 | **L** (`security/`) | 🎨 |
| 23 | **주변 공영주차장 3곳 + 요금** — 전국주차장정보표준데이터를 주 1회 받아 저장 | 터치수원이 주변 주차장 정보를 제공 ([수원시](https://www.suwon.go.kr/sw-www/sw-visitsuwon/sw-visitsuwon-04/sw-visitsuwon-04-03.jsp)). 지금 "주변" 탭에는 버스 · 지하철만 있음. 실시간 데이터는 아님 ([data.go.kr](https://www.data.go.kr/dataset/15012896/openapi.do)) | 중 | **L** (테이블 · 마이그레이션) | 🎨 |
| 24 | **행사 당일 날씨** (기상청 단기예보, 3일 안 행사만) | 구석구석 리뷰에서 "날씨와 축제 일정을 같이 본다"를 장점으로 꼽음 ([App Store](https://apps.apple.com/kr/app/id417340980)). 개발계정 하루 10,000회, 5km 격자 변환 필요 ([data.go.kr](https://www.data.go.kr/data/15084084/openapi.do)). 서버에서 3시간마다 캐시 | 중 | **L** (API 키 설정) | 🎨 |
| 25 | **하루 코스** — 찜한 행사 + 명소를 시간순으로 놓고 지도에 순서 선 | 터치수원 AI 추천코스 · 구석구석 코스 설계 · 트리플 동선 ([수원시](https://www.suwon.go.kr/sw-www/sw-visitsuwon/sw-visitsuwon-04/sw-visitsuwon-04-03.jsp), [App Store 트리플](https://apps.apple.com/kr/app/트리플-최저가-예약부터-여행계획까지/id1225499481)). 15번(명소) 다음에 해야 함. 경로 최적화는 범위 밖 | 대 | M (저장하면 **L**) | 🎨 |

## 행사 하나 = 주소 하나 — 검색 · 공유 · 설치의 기반

지금 구조는 상세를 JS 가 그립니다. 그래서 `/` 와 `/?event=1` 이 둘 다 같은 48,410바이트 HTML 이고, og 메타도 사이트 공통 한 벌뿐입니다 ([?event=1](https://suwonbible.com/?event=1)). 카카오톡 공유는 `Kakao.Share.sendDefault` 로 행사 정보를 직접 넣으니 괜찮습니다. 하지만 링크 복사로 다른 메신저에 붙이거나 검색엔진이 긁어 갈 때는 행사 정보가 보이지 않습니다. **Spring 이 `/events/{id}` 를 서버에서 그려 행사별 `<title>` · og · JSON-LD 를 넣는 것**이 SEO 와 PC 공유(20번)를 한 번에 해결합니다.

**주의할 점이 하나 있습니다.** 구글의 Event 리치 결과(검색 결과에 행사 카드로 뜨는 것)는 **지원 지역에 한국 · 한국어가 없습니다** ([Google Search Central](https://developers.google.com/search/docs/appearance/structured-data/event)). JSON-LD 는 비용이 작아 넣어 둘 만하지만, 국내 노출 효과는 사이트맵 · 네이버 등록 · og 쪽이 큽니다.

PWA(설치형 웹 앱)는 manifest 만 있고 **서비스 워커가 없습니다** ([sw.js 404](https://suwonbible.com/sw.js)). iOS 26 은 홈 화면에 추가한 사이트를 기본으로 웹 앱으로 엽니다 ([firt.dev](https://firt.dev/notes/pwa-ios/)). 웹 푸시와 배지는 iOS 16.4+ 에서 **홈 화면에 설치했을 때만** 동작합니다 ([WebKit](https://webkit.org/blog/13878/web-push-for-web-apps-on-ios-and-ipados/)). 그래서 서비스 워커와 설치 안내를 먼저 해 두면 나중에 푸시를 할지 정할 때 선택지가 넓어집니다.

### ③ 기술 기반

| # | 무엇 | 왜 (근거) | 공수 | 등급 | 시안 |
|---|---|---|---|---|---|
| 26 | **성능 기준선 먼저 재기** — Lighthouse + `web-vitals` 로 LCP · INP · CLS 기록 | 지금 실측 숫자가 없음(감사는 curl 만 함). 기준 LCP ≤ 2.5초 · INP ≤ 200ms · CLS ≤ 0.1 ([web.dev](https://web.dev/articles/vitals)). 전후 숫자가 있어야 포트폴리오에 쓸 수 있음 | 소 | S~M | — |
| 27 | **서비스 워커** — 앱 껍데기는 cache-first, `/api/events` 는 오래된 값을 먼저 보여 주고 뒤에서 갱신, 오프라인 화면. **카카오 지도 타일 · SDK 는 캐시하지 않음** | `sw.js` 404, 오프라인 화면 없음. 캐시 이름에 버전을 붙여 배포 때 지움 | 중 | M | 🎨 (오프라인 화면) |
| 28 | **행사별 페이지 `/events/{id}`** — 서버에서 그린 `<title>` · description · `og:*`(포스터) · `canonical` · schema.org Event JSON-LD(`eventStatus` · `isAccessibleForFree`) | 모든 `?event=` 가 같은 HTML. og 는 한국어 고정 한 벌 (PROGRESS Q3 #252). 지난 행사는 404 대신 "종료" 표시 + 비슷한 진행 중 행사 링크 | 중 | M | 🎨 (새 페이지) |
| 29 | **홈 화면 설치 안내** — Android 는 `beforeinstallprompt`, iOS 는 "공유 → 홈 화면에 추가" 안내 한 장 | 27번이 있어야 Android 설치 배너가 뜸. Chrome 의 2026년 설치 조건은 이번 조사에서 확인하지 못함 | 소 | M | 🎨 |
| 30 | **스크립트 로드 정리** — 28개 동기 `<script>` 에 `defer`, 모듈 묶기 검토 | `index.js` 217KB + 모듈 19개 + i18n 이 모두 동기 로드 (`index.html:29-552`) | 중 | M | — |
| 31 | **정적 파일 해시 이름 + 긴 캐시(`immutable`)** | 지금은 `no-cache` 라 요청 28개 이상이 매번 304 왕복. **#128 에서 일부러 단순하게 고른 결정을 다시 볼지 사용자 확인 필요** | 중 | **L** (`application.properties`) | — |
| 32 | **지도 키보드 접근성** — 카드 ↔ 마커 양방향 포커스, 지도 영역 `role="region"`, 칩 · 닫기 버튼 24×24px 이상, 하단 시트가 포커스를 가리지 않기 | WCAG 2.2 의 드래그 대체 · 대상 크기 · 포커스 가림 항목 ([W3C](https://www.w3.org/TR/WCAG22/)). PROGRESS 보류 항목(버스 "+N" 누르면 포커스가 사라짐, ‹ › 대비 1.75:1)과 묶기 | 중 | M | 🎨 (대비 · 크기가 바뀌면) |
| 33 | 🔧 **Playwright 화면 시험을 CI 에 연결** | 틀은 있는데 CI 에 연결되지 않음. PROGRESS 첫 줄에 이미 있음 (`package.json`) | 소~중 | **L** (`.github/`) | — |

## ④ 나중 · 보류 후보

| # | 무엇 | 왜 보류 | 공수 | 등급 |
|---|---|---|---|---|
| 34 | **웹 푸시: 찜한 행사 D-1 · 곧 끝남 알림** — ⚠️ **사용자 결정 재검토 필요** (11/9 결정: 찜 알림은 메일 · 푸시 없이 화면 안에서만) | 웹 푸시 사례는 회사 발표 수치뿐 (SUUMO 푸시 열람률 31% — [web.dev](https://web.dev/case-studies/suumo.md.txt)). VAPID 비밀값 · 구독 테이블 · 개인정보 처리방침 수정이 필요. iOS 는 설치한 사용자만 받음. 주간 이메일 요약도 같은 결정에 걸림 | 중~대 | **L** |
| 35 | **TourAPI 행사정보 · KOPIS 공연으로 데이터 보강** | 행사 수를 늘리는 근본 해결. TourAPI 는 무료이고 이용 제한이 없음 ([data.go.kr](https://www.data.go.kr/data/15101578/openapi.do)). 다만 KorService2 는 법정동코드 방식이라 옛 예제를 쓰면 안 되고, 기존 merge 로직에 중복 판정을 더해야 함 | 중~대 | **L** (키 · 출처 칸) |
| 36 | **찜 목록 공유 링크 · "찜 N명" 표시** | Apple Maps Guides 형식 ([Apple](https://support.apple.com/guide/maps/mps77b2164f4/mac)). 이용자가 적을 때는 숫자가 작아 오히려 역효과가 날 수 있어 일정 수 이상일 때만 보여 줌 | 중 | M~L |
| 37 | **그 밖에 계속 보류** — 대상(어린이 · 가족) 칩 (재단 121건 중 "대상" 칸이 1건뿐) · 가격대 필터 ("작품별 상이" 같은 글은 판정 불가) · 한 줄 후기 / 현장톡 (신고 · 관리 부담) · 실시간 혼잡도 (대신 큰 축제 기간에 카카오맵 축제 지도 링크 — [카카오](https://www.kakaocorp.com/page/detail/12194)) · 행사 정보 번역 2단계 · 무장애(배리어프리) 정보 · View Transitions(화면 전환 애니메이션) · 스탬프 투어 | 데이터가 부족하거나, 운영 부담이 크거나, 앞 항목(15 · 28)이 먼저 필요함 | — | — |

## 먼저 짚어 둘 불확실한 사실

| 항목 | 상태 |
|---|---|
| 구글 Event 리치 결과 | 공식 문서상 **한국 · 한국어 미지원** ([Google](https://developers.google.com/search/docs/appearance/structured-data/event)). 네이버가 schema.org Event 를 쓰는지는 확인 못 함 |
| 위치정보법 신고 의무 | 좌표를 서버로 보내지 않고 브라우저 안에서만 쓰는 경우에 대해 **비공식 블로그들의 해석이 서로 엇갈림** ([캐치시큐](https://www.catchsecu.com/archives/14060), [i-boss](https://www.i-boss.co.kr/ab-6141-55015)). 방통위 · KISA 공식 해석은 찾지 못함 → 좌표를 서버로 보내지 않는 설계 + 버튼 옆에 안내 문구, 확실히 하려면 KISA 문의 |
| "진행 중 약 6건" | 시작 · 종료일만으로 낸 계산값. 화면의 "진행 중 N"(진행 날짜 기준)과 다를 수 있음 |
| 웹 푸시 · 개인화 효과 수치 | 회사 발표뿐. Eventbrite "개인화로 클릭률 9배"는 원문 확인 실패 → **인용 금지** |
| 캘린더 추가 → 참석률 상승 | 버튼을 파는 회사의 주장뿐, 독립 연구 없음 ([AddEvent](https://www.addevent.com/blog/how-to-increase-event-attendance-with-add-to-calendar-buttons)) |
| 클러스터러 기본값 · Chrome 설치 조건(2026) | 카카오 공식 레퍼런스를 열어 보지 못함 · 최신 기준 미확인 → 구현 전에 확인 |
| 재단 포스터 재가공(썸네일) | 저작권 · 이용 조건 미확인 |
| 예매 URL 데이터 | 재단 API 에 예매 링크 칸이 있는지 미확인 |

## 포트폴리오에서 이야깃거리가 되는 것

**숫자로 보여 줄 수 있는 "문제 → 해결"** 이 가장 좋은 재료입니다. 포스터 썸네일(7)은 "카드 한 장에 290KB → 몇십 KB", 지난 행사 숨김(1)은 "153건 중 127건이 지난 행사 → 기본 화면 정리"처럼 실측으로 시작하는 이야기를 만들 수 있습니다. 26번에서 재는 Lighthouse 전후 수치를 붙이면 더 좋습니다. **행사별 페이지(28)** 는 "JS 로만 그려 검색 · 미리보기에 안 잡혔다 → 서버 렌더로 바꿨다"는 구조 문제 해결 이야기가 되고, "구글 리치 결과는 한국 미지원이라 네이버 · og 를 우선했다"는 판단을 결정 기록으로 남기면 근거를 보고 골랐다는 것을 보여 줄 수 있습니다. **내 주변(22)** 은 "법 해석이 엇갈려서 좌표를 서버로 보내지 않게 설계했다 + 보안 헤더 변경은 L 등급으로 검증했다"로 개인정보 감각과 절차를 함께 보여 줍니다. 추천 기능을 만든다면 Eventbrite 가 겪은 콜드 스타트 문제(새 행사에는 이용 데이터가 없음, [Elastic 사례](https://www.casestudies.com/company/elastic/case-study/eventbrite-customer-case-study))를 근거로 "협업 필터링 대신 규칙 기반 추천을 골랐다"는 결정 기록 자체가 이야깃거리입니다. 마지막으로 **명소 화면(15)** 은 "수원시 공식 앱에도 없는 '행사 + 명소 한 지도'"로 서비스의 자리를 설명하기 좋습니다.

## 결론

이 서비스의 다음 한 걸음은 기능을 더 얹는 것보다 **이미 가진 데이터를 제대로 보여 주는 것**입니다. 명소 75곳은 숨어 있고, 지난 행사 127건은 지도를 어지럽히고, 행사 153건은 검색엔진이 읽을 수 없습니다. 이 셋을 고치는 1 · 2 · 3 · 15 · 28번이 사용자가 느끼는 변화도, 포트폴리오 이야기도 가장 큽니다. L 등급 작은 일(8 · 14 · 22의 위치 권한 헤더)은 PR 하나로 묶어 검증 비용을 한 번만 치르는 것이 효율적이고, 웹 푸시(34)는 11/9 결정을 다시 볼지 사용자가 먼저 정해야 합니다. 그 사이에 서비스 워커(27)와 설치 안내(29)를 먼저 해 두면 푸시를 언제 결정하든 바로 이어 갈 수 있습니다.
