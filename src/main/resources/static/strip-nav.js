// 지도 하단 카드 줄 넘기기 (11/11) — 좌우 화살표 버튼 · 휠 · 키보드 ← → 로 한 장씩 + 위치 표시 글
//  - 11/13 Q4 D안부터 카드 줄은 모바일만 (PC 는 상세 칸 — pc-card.js pcKeyAction)
//  - 터치 · 트랙패드 좌우는 브라우저 기본 가로 스크롤 그대로
//  - 화살표는 처음 카드에서 이전, 끝 카드에서 다음을 숨김
//  - 휠은 세로가 더 클 때만 한 장 (가로가 크면 트랙패드 좌우라 기본 스크롤), 한 번 굴림에 여러 장 넘어가지 않게 잠깐 쉼
// 시험: node --test src/test/js/ (CI 에서 실행)

// 화면 언어 (i18n.js, node 시험 = 한국어)
var stripI18n = typeof I18n !== "undefined" ? I18n : require("./i18n.js").I18n;
var WHEEL_GAP_MS = 350;

// 지금 카드(current)에서 delta 만큼 옮긴 카드 번호 (처음 · 끝을 넘지 않음, 카드가 없으면 -1)
function stripStepTarget(current, delta, count) {
  if (count <= 0) return -1;
  var from = current < 0 ? 0 : current;
  return Math.max(0, Math.min(count - 1, from + delta));
}

// 화살표 보이기: 이전 · 다음 카드가 있을 때만
function stripArrowState(index, count) {
  return { prev: count > 1 && index > 0, next: count > 1 && index < count - 1 };
}

// 휠 한 번 → 옮길 장 수 (1 · -1 · 0). lastStepAt = 직전에 휠로 옮긴 시각(ms)
function wheelStep(deltaX, deltaY, lastStepAt, now) {
  if (Math.abs(deltaY) <= Math.abs(deltaX)) return 0;
  if (now - lastStepAt < WHEEL_GAP_MS) return 0;
  return deltaY > 0 ? 1 : -1;
}

// 스크롤이 멈췄을 때 고를 카드 번호. cards = [{ left, width }] (줄 안 위치), viewLeft = scrollLeft, viewWidth = 줄 폭
//  - 지금 고른 카드(current)가 줄 안에 다 보이면 그대로: 넓은 PC 줄에서 첫 · 끝 카드는 가운데로 못 오므로
//    "가운데에 가장 가까운 카드"로만 고르면 옆 카드로 바뀌고 지도까지 옮겨감 (#206 검증 지적)
//  - 아니면(손으로 밀어 화면 밖으로 나감) 가운데에 가장 가까운 카드 — 휴대폰은 한 장만 다 보여서 예전과 같음
function stripSettleIndex(current, cards, viewLeft, viewWidth) {
  if (cards.length === 0) return -1;
  var viewRight = viewLeft + viewWidth;
  var now = cards[current];
  if (now && now.left >= viewLeft - 1 && now.left + now.width <= viewRight + 1) return current;
  var center = viewLeft + viewWidth / 2;
  var best = 0;
  var bestDist = Infinity;
  cards.forEach(function (card, i) {
    var dist = Math.abs(card.left + card.width / 2 - center);
    if (dist < bestDist) {
      bestDist = dist;
      best = i;
    }
  });
  return best;
}

// 카드 줄 위치 표시. nearOrder = 마커 · 목록을 눌러 그 행사에서 가까운 순으로 다시 놓았나
//  - PC 는 지도를 열면 카드 줄을 기본으로 띄움(11/11) → 그때는 오른쪽 목록 순서 그대로라 "목록 순"
//  - 모바일(P3, 11/13 확정 시안)은 카드 아래 "밀어서 다음 행사 · 1 / 32"
//  - 고른 카드가 없으면(index < 0) 0 이 아니라 1 부터 셈 → "· 0 / N" 이 보이지 않게
function stripLabelText(nearOrder, index, count, mobile) {
  if (count <= 0) return "";
  var head = stripI18n.t(mobile ? "strip.swipe" : nearOrder ? "strip.near" : "strip.listOrder");
  return head + " · " + (Math.max(index, 0) + 1) + " / " + count;
}

// 마커를 누르지 않아도 카드 줄을 띄우나: 모바일 지도 탭이고 카드가 있을 때
//  - 모바일은 지도 탭일 때 (P3 — 홈 · 목록 · 찜 · 검색 화면이 지도를 덮고 있으면 안 띄움), 지도 빈 곳을 눌러도 닫지 않음
//  - PC 는 카드 줄이 없음 (11/13 Q4 D안 — 지도 | 상세 칸 | 목록, 상세 칸이 대신함)
function stripDefaultShown(isMobile, count, mapTabOpen) {
  if (count <= 0 || !isMobile) return false;
  return !!mapTabOpen;
}

// 카드 줄 위 "이 장소 행사 1 / 6" 띠의 수 (같은 장소 행사가 2개 이상일 때만, 아니면 빈 글 = 띠 숨김)
function placeBandCount(groupIndex, groupSize) {
  if (!(groupSize > 1)) return "";
  return Math.max(groupIndex, 0) + 1 + " / " + groupSize;
}

// 지금 목록이 무엇을 거른 것인지 짧은 이름 (상세 넘기기 "상세 · 진행 중 2 / 9"). 거른 게 없으면 빈 글
//  - dateValue "today" = 홈 "전체 →" · 홈 끝 넘김이 켜는 '진행 중' (홈 수 N 과 같은 판정)
//  - statusTab = 목록 위 탭 (open 진행 중 · upcoming 진행 예정)
function listScopeName(dateValue, statusTab) {
  if (dateValue === "today" || statusTab === "open") return stripI18n.t("filter.today");
  if (statusTab === "upcoming") return stripI18n.t("filter.upcoming");
  return "";
}

// 상세 위 넘기기 줄 글: "상세 · 진행 중 2 / 9" (거른 이름이 없으면 "상세 · 2 / 9")
function detailPagerLabel(scopeName, index, count) {
  return stripI18n.t("strip.detail") + " · " + (scopeName ? scopeName + " " : "") + (index + 1) + " / " + count;
}

// 상세를 좌우로 밀기 → 옮길 행사 수 (1 다음 · -1 이전 · 0 그대로). dx · dy = 손가락이 움직인 거리 (끝 - 시작)
// 세로 스크롤과 헷갈리지 않게 가로가 60px 이상이고 세로의 2배보다 클 때만
var SWIPE_MIN_PX = 60;
function swipeStep(dx, dy) {
  if (Math.abs(dx) < SWIPE_MIN_PX || Math.abs(dx) < Math.abs(dy) * 2) return 0;
  return dx < 0 ? 1 : -1;
}

// 키보드 ← → → 옮길 장 수. k = { key, tag(포커스 요소 태그), editable, role, alt(조합키), handled(이미 처리됨) }
// 입력칸에서 치는 중 · 탭 줄처럼 자기 화살표 키를 쓰는 곳 · 조합키(Alt+← 뒤로 가기 등)는 그대로 둠
function stripKeyStep(k) {
  if (k.handled || k.alt || k.editable || k.role === "tab") return 0;
  if (k.tag === "INPUT" || k.tag === "TEXTAREA" || k.tag === "SELECT") return 0;
  if (k.key === "ArrowRight") return 1;
  if (k.key === "ArrowLeft") return -1;
  return 0;
}

// ===== 이 장소 행사 목록 (하단 시트, 12/02 확정 시안 2-A — docs/design/2026-12-02-map-place-list.md) =====
// 띠 "이 장소 행사 1 / 5" 를 누르면 그 장소 행사 전부가 날짜순으로 올라옴 (행 = 그 행사 카드로 이동)

// 같은 장소 행사(이미 시작일 순, index.js groupByDate)에서 지금 보는 행사의 자리. 없으면 -1
function placeListIndex(ids, currentId) {
  for (var i = 0; i < ids.length; i++) {
    if (ids[i] === currentId) return i;
  }
  return -1;
}

// 띠(버튼)의 보조기기 이름 = 보이는 글 "이 장소 행사 1 / 5 · 장소" + ", 5개 목록 열기"
//  - 보이는 글로 시작해야 음성 제어로 화면 글 그대로 말해 누를 수 있음 (WCAG 2.5.3 Label in Name, 12/02 검증)
//  - 뒤에 "5개 목록 열기" 를 붙여 무엇이 열리는지 알림
function placeBandAria(groupIndex, groupSize, place) {
  var name = stripI18n.t("card.placeBand", { n: placeBandCount(groupIndex, groupSize) });
  if (place) name += " · " + place;
  return name + ", " + stripI18n.t("placeList.open", { n: groupSize });
}

// 시트 머리 아래 줄 "이 장소 행사 5개 · 날짜순"
function placeListCountText(count) {
  return stripI18n.t("placeList.count", { n: count });
}

// 행 오른쪽 배지 하나: 보는 중 > 진행 예정(D-n) > 진행 중 · 종료(상태). 날짜 모르는 행사면 빈 글 = 배지 없음
//  - 카드는 상태 + D-day 두 개지만 행은 좁아서 하나만 (진행 예정은 언제 시작인지가, 진행 중은 지금 볼 수 있다는 게 중요)
function placeListBadge(status, current) {
  if (current) return "viewing";
  if (status === "upcoming") return "dday";
  if (status === "open" || status === "ended") return "status";
  return "";
}

// 행을 눌렀을 때: 이미 보는 행사면 닫기만, 아니면 그 카드로 이동
function placeListPick(rowId, currentId) {
  return rowId === currentId ? "close" : "move";
}

// 손잡이 · 머리를 아래로 끌다 놓았을 때 닫나. dy = 아래로 끈 거리(px), ms = 끈 시간
//  - 80px 넘게 끌었거나, 짧아도 빠르게 튕겼으면(0.5px/ms 이상, 20px 이상 — 손떨림은 빼고) 닫음
var SHEET_CLOSE_PX = 80;
var SHEET_FLICK_SPEED = 0.5;
function sheetDragClose(dy, ms) {
  if (dy >= SHEET_CLOSE_PX) return true;
  return dy >= 20 && ms > 0 && dy / ms >= SHEET_FLICK_SPEED;
}

// 시트가 열릴 때 지도를 얼마나 올릴지(px, map.panBy 의 y). 0 = 그대로
//  - 마커가 시트 윗변 margin 안쪽까지 보이면 그대로. 가리면 시트 위 보이는 칸 가운데로 (12/02 검증: 작은 화면에서 핀이 시트 뒤로 숨음)
//  - 모든 값은 지도 상자 기준 y(px): markerY = 마커, sheetTop = 시트 윗변
function placeSheetPanY(markerY, sheetTop, margin) {
  if (!(sheetTop > 0) || markerY < sheetTop - margin) return 0;
  return Math.round(markerY - sheetTop / 2);
}

if (typeof module !== "undefined") {
  module.exports = {
    WHEEL_GAP_MS: WHEEL_GAP_MS,
    stripStepTarget: stripStepTarget,
    stripArrowState: stripArrowState,
    wheelStep: wheelStep,
    stripSettleIndex: stripSettleIndex,
    stripKeyStep: stripKeyStep,
    stripLabelText: stripLabelText,
    stripDefaultShown: stripDefaultShown,
    placeBandCount: placeBandCount,
    listScopeName: listScopeName,
    detailPagerLabel: detailPagerLabel,
    SWIPE_MIN_PX: SWIPE_MIN_PX,
    swipeStep: swipeStep,
    placeListIndex: placeListIndex,
    placeBandAria: placeBandAria,
    placeListCountText: placeListCountText,
    placeListBadge: placeListBadge,
    placeListPick: placeListPick,
    SHEET_CLOSE_PX: SHEET_CLOSE_PX,
    SHEET_FLICK_SPEED: SHEET_FLICK_SPEED,
    sheetDragClose: sheetDragClose,
    placeSheetPanY: placeSheetPanY,
  };
}
