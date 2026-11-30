# 행사별 페이지 `/events/{id}` — 화면은 그대로, 서버가 head · 본문 글자를 채움 (11/30)

개선 후보 28번 (11/26 딥 서치, 효과 순서 1 · 2 · 3 · **28** · 7).

## 문제

- 행사 상세는 `/?event=번호` 로만 열렸고 서버는 어느 주소든 같은 `index.html` 을 돌려줬다
- → 카카오톡 · 메신저 미리보기, 네이버 · 구글 검색 결과가 모든 행사에서 "수원바이블 · 수원 문화지도" 하나로 보였다
- → 사이트맵에 행사 주소를 넣으면 같은 문서 여러 개가 되어 #275 때 뺐다 (PROGRESS 나중에 할 일)

## 고른 안 — A + B 장점 섞기 (사용자 11/30)

| | A안 | B안 | **고른 안** |
|---|---|---|---|
| 화면 | 첫 화면 그대로, 그 행사 상세가 열림 | 따로 된 행사 소개 페이지 | **첫 화면 그대로** (A) |
| 서버가 채우는 것 | head (title · description · og · canonical · JSON-LD) | head + 본문 글자 | **head + 본문 글자** — 본문은 `<noscript>` 안 (B 의 장점) |
| 시안 | 필요 없음 | 필요 | **필요 없음** — JS 가 켜진 사람 화면은 안 바뀜 |

- 본문 글자: 네이버 로봇은 JS 를 다 돌리지 않아 head 만으로는 본문이 비어 보일 수 있다 → 서버가 행사 이름 · 포스터 · 기간 · 시간 · 장소 · 요금 · 문의 · 주최 · 소개 · 원문 링크를 `<noscript><article class="ssr-event">` 로 넣는다. JS 가 켜진 브라우저는 이 칸을 그리지 않으므로 화면 시안(4-2)이 필요 없다
- 버린 것: B안의 별도 페이지 — 공유 링크를 누른 사람이 앱과 다른 화면을 먼저 보고, 화면이 두 벌이 되어 고칠 곳이 늘어남

## 구현

- `EventPageController` `GET /events/{id}` (숫자만) → `EventPageService.find`
  - 있음 → 200, `EventPageRenderer.render` (static/index.html 을 읽어 head 줄을 정규식으로 바꿈)
  - 합쳐져 숨은 행 → 301 대표 행사 `/events/{대표}` (옛 공유 링크도 이어지게)
  - 없음 · 인스타 스위치 꺼짐 → 404 + 첫 화면 + `noindex` (지워진 인스타 행사 링크도 앱은 열림)
- `<title>` 의 `data-i18n` 을 뺌 → i18n.js 가 행사 제목을 사이트 이름으로 덮지 않음. 이후 상세를 여닫으면 JS 가 탭 제목을 같은 모양으로 맞춤
- 미리보기 그림: 재단 포스터(절대 주소) · 인스타 사진(`/media/insta/..` → 운영 주소 붙임) · 없으면 기본 공유 그림. 포스터면 `og:image:width/height`(1200x630) 줄을 뺌
- JSON-LD `schema.org/Event`: 시작일이 없으면 넣지 않음(검색엔진이 행사로 받지 않음). `< > &` 를 `<` 등으로 바꿔 제목에 `</script>` 가 있어도 끊기지 않음. CSP 는 데이터 블록(`application/ld+json`)을 실행하지 않으므로 그대로
- `sitemap.xml` 은 서버가 만듦(정적 파일 삭제): 공개 화면 3개 + 화면에 보이는 행사 중 끝나지 않은 것(진행 중 + 예정). 지난 행사 · 날짜 모름 · 합쳐진 행은 뺌
- `index.html`: `<link rel="canonical" href="https://suwonbible.com/">` (예전 `/?event=` 주소는 첫 화면으로 모임), 상대 링크 5곳을 절대 주소로 (`/events/5` 에서 `login.html` 이 `/events/login.html` 로 깨지는 것 막음)
- `event-url.js`: 처음 주소에서 행사 번호(`/events/번호` · 예전 `?event=번호`), 주소 기록(`/events/번호[?route=1]`), 공유 링크 `/events/번호`
- 운영 주소 `https://suwonbible.com` 은 robots.txt · index.html og 처럼 코드에 고정 (application.properties 를 바꾸면 L 등급이고, og · canonical 은 언제나 운영 주소여야 함)

## 남은 것

- PC 상세 칸은 지금도 주소에 기록하지 않음 → 개선 20번(PC 공유 단추 + PC 상세 주소 기록)에서
- 서치콘솔 · 서치어드바이저 사이트맵 제출은 사용자 (개선 4번)
- 구글 행사 리치 결과는 한국 미지원 → 효과는 네이버 · og 미리보기 위주
