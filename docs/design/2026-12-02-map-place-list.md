# 지도 탭 "이 장소 행사" 목록 — 확정 시안 2-A (12/02)

- 시안: [이 장소 행사 목록 시안](https://claude.ai/artifact/JZquSDacoCioYmiAMUTyz6) (비공개, 참고용) — 개발 기준 **2-A 띠 버튼 + 하단 시트**
- 계기: 모바일 지도 탭에서 같은 장소 행사가 많으면(예: 수원화성박물관 5개, 행궁 10개 넘음) 카드 줄을 한 장씩 밀어야만 전부 볼 수 있음. 띠 "이 장소 행사 1 / 5" 는 수만 보여 주고 누를 수 없었음
- 범위: **모바일 지도 탭만**. PC 는 카드 줄이 없고(가운데 상세 칸 · 오른쪽 목록, 11/13 Q4) 그대로

## 결정: 2-A (띠 버튼 → 하단 시트)

| 후보 | 내용 | 결과 |
|---|---|---|
| 2-A | 띠를 버튼으로, 누르면 아래에서 시트(최대 약 60vh) | **선택** |
| 그 밖 | 카드 줄 안 펼침 · 전체 화면 목록 등 | 안 씀 |

- 10개가 넘어도 시트 안에서만 스크롤 → 화면 구조가 바뀌지 않음
- 시트가 화면 60% 까지만 올라와 위쪽 지도 · 고른 마커가 계속 보임 (어느 장소 목록인지 잃지 않음)
- 길찾기 · 공유 창과 같은 틀(`.route-sheet`)이라 닫는 방법 · 포커스 · 뒤로 가기가 이미 익숙함

## ① 띠 버튼 `#previewPlaceBand` (카드 줄 위)

| 항목 | 값 |
|---|---|
| 보일 때 | 같은 장소 행사가 2개 이상일 때만 (전과 같음, `placeBandCount`) |
| 요소 | `<button>` (전엔 `<div>`). `aria-haspopup="dialog"` · `aria-controls="placeSheet"` · `aria-expanded` (열림 true) |
| 모양 | 알약 높이 44px · `border-radius: 22px` · 바탕 `--text` · 글자 `--bg` · 13px · 그림자 `--shadow-float` · 화면 양옆 16px 안 (`max-width: calc(100% - 32px)`) |
| 내용 | "이 장소 행사 **1 / 5**" + " · 장소명"(흐리게 0.75, 길면 장소만 줄임표) + 세로 구분선(1×16, 글자색 35%) + "**목록**" + ▾ (svg `M6 9l6 6 6-6`, 16px) |
| 보조기기 이름 | `aria-label` = 보이는 글로 시작 "이 장소 행사 1 / 5 · 장소, 5개 목록 열기" (`card.placeBand` + `placeList.open`, strip-nav.js `placeBandAria`) |
| 포커스 | `outline 2px --accent`, 2px 띄움 |

전엔 모바일 띠에서 장소명을 숨겼음(카드 안 장소 줄과 겹침). 시안이 장소명을 보여 주므로 다시 보이되 줄임표로 폭을 넘지 않게.

## ② 시트 `#placeSheet` (2-A)

| 항목 | 값 |
|---|---|
| 덮개 | `--dim-soft` (밝은 rgba(0,0,0,.25) · 어두운 .45) — 길찾기 덮개(`--dim` .5)보다 옅게, 뒤 지도 · 마커가 보이게 |
| 시트 | 바탕 `--bg`, 위 모서리 16px, 높이 = 내용만큼 · 최대 `60vh`(지원하면 `60dvh`), 아래 안전 영역 띄움(`.route-sheet`, `box-sizing: border-box` 라 안전 영역도 60vh 안) |
| 손잡이 | 40×5, 3px 둥글게, `--line-strong` |
| 머리 | 장소명 17px 굵게 (길면 줄바꿈) / "이 장소 행사 5개 · 날짜순" 13px `--sub` / 오른쪽 44×44 ✕ (`.icon-btn`) · 아래 선 `--line` |
| 목록 | `<ul>`, 시트 안에서만 세로 스크롤, `overscroll-behavior: contain` |
| 행 | `<button>` 최소 높이 72px · 왼쪽 20px · 아래 선 `--line`. [포스터 48×64] 제목 15px 굵게 한 줄 줄임표 / 날짜 · 시간 12px `--sub`(`cardDateText` 그대로) [배지] |
| 포스터 | 사진 없음 · 못 불러옴 → 기본 그림 (P6 `defaultPosterHtml` · `posterOnError`, 꾸밈 그림이라 `alt=""`) |
| 배지 (하나만) | 보는 중 > 진행 예정 D-n > 진행 중 · 종료(상태 배지) > 날짜 모름이면 없음 (`placeListBadge`). 카드는 상태 + D-day 두 개지만 행이 좁아 하나 |
| 보는 행사 행 | 바탕 `--accent-soft` + 왼쪽 3px `--accent` 막대(색 말고 모양 표시), 배지 "보는 중" 바탕 `--accent` 글자 `--on-accent`, `aria-current="true"` |
| 순서 | 그 장소 행사 전부, 시작일 순 (마커를 만들 때 정한 `item.group` = `groupByDate` 그대로 → 띠의 "1 / 5" 와 같은 번호) |

## ③ 동작

| 동작 | 결과 |
|---|---|
| 띠 누름 (또는 Enter · Space) | 시트 열림. 보는 행사 행이 보이게 스크롤 + 그 행에 포커스 (없으면 창 안 첫 버튼). 시트가 마커를 가리면 지도를 올려 마커를 시트 위 칸 가운데로 (`placeSheetPanY`, 닫을 때 되돌리지 않음) |
| 다른 행사 행 누름 | 시트 닫고 그 카드로: `previewEventId` → 마커 강조 · 이동(`moveMarkerTo`) → 띠 · 위치 글(`updatePreviewLabel`) → 카드 줄 부드럽게 스크롤(`scrollStripTo(card, true)`) — 카드 넘김(`stepPreview`)과 같은 순서 |
| 보는 행사 행 누름 | 닫기만 |
| 닫기 | ✕ · 덮개 누름 · Esc · 손잡이/머리 아래로 끌기(80px 이상, 또는 20px 이상을 0.5px/ms 이상으로 튕김 — `sheetDragClose`) · 뒤로 가기(nav 칸 `"placeList"`, 주소는 그대로) |
| 닫힌 뒤 포커스 | 띠로 돌아감 (`dialogFocus`) |
| 같이 닫힘 | 카드 줄을 다시 그림(필터 · 마커 · 언어) · 지도 탭을 떠남(`hidePreview`: 홈 · 목록 · 찜 · 검색 · PC 폭) |
| 열린 동안 | 키보드 ← → 카드 넘김 안 함(덮개가 카드 줄 · 지도 터치를 막음), 뒤 페이지 스크롤 잠금(`body:has`), 토스트는 화면 위쪽 |
| 움직임 줄이기 | 올라오는 애니메이션 · 끌다 놓을 때 되돌아가는 움직임 없음 |

## 접근성

- 시트 `role="dialog"` `aria-modal="true"`, 이름 = 장소명(`aria-labelledby`), 설명 = 개수 줄(`aria-describedby`)
- 행은 버튼, 지금 행사 `aria-current="true"`, 포스터는 `aria-hidden`/`alt=""` (바로 옆 제목이 이름)
- 띠 버튼의 보조기기 이름은 보이는 글 그대로 시작하고 뒤에 "5개 목록 열기" (WCAG 2.5.3 Label in Name — 음성 제어로 화면 글을 말해도 잡힘)
- 열린 동안 Tab · Shift+Tab 은 시트 안에서만 돎 (dialog-focus.js `tabTrapTarget`) — 덮개 뒤 카드 줄 · 탭 막대로 나가지 않게
- 누를 자리 전부 44px 이상 (띠 44 · ✕ 44 · 행 72)

## 다크 테마

- 색은 전부 theme.css 토큰 (`--bg` `--text` `--line` `--line-strong` `--sub` `--accent` `--accent-soft` `--on-accent` `--surface` `--dim-soft`). 새 토큰은 `--dim-soft` 하나 (밝은 · 어두운 · 직접 고름 세 곳)
- "보는 중" 글자는 시안의 흰 글자 대신 `--on-accent`: 밝은 테마는 흰색 그대로, 어두운 테마는 주 색이 밝아져 흰 글자 대비가 모자라서 진한 글자

## 글 (i18n 4개 언어)

| 키 | ko |
|---|---|
| `card.placeList` | 목록 |
| `placeList.count` | 이 장소 행사 {n}개 · 날짜순 |
| `placeList.viewing` | 보는 중 |
| `placeList.open` | {n}개 목록 열기 (띠 이름 뒤에 붙음) |

## 코드

- 마크업: `index.html` `#previewPlaceBand`(button) · `#placeSheet`
- 순수 규칙(시험): `strip-nav.js` `placeListIndex` · `placeBandAria` · `placeListCountText` · `placeListBadge` · `placeListPick` · `sheetDragClose` → `src/test/js/strip-nav.test.js`
- 화면: `js/index.js` `openPlaceSheet` · `closePlaceSheet` · `placeSheetShown` · `placeRowEl` · `pickPlaceRow` · `setupPlaceSheetDrag`
- 모양: `css/index.css` 모바일 구간 `.place-band` · `.place-sheet` · `.place-row`
