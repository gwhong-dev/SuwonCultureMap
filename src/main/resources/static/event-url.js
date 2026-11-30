// 행사별 주소 (개선 28번): 상세가 열린 행사 = /events/번호, 아무것도 안 열림 = /
//  - 서버(EventPageController)가 /events/번호 에 그 행사 제목 · 미리보기 · 검색용 정보를 채운 첫 화면을 돌려줌
//  - 예전 공유 링크 /?event=번호 도 계속 읽음 (카카오톡 등에 이미 퍼진 주소)
//  - 길찾기 창까지 열렸으면 ?route=1, 저장소가 막힌 브라우저의 언어는 ?lang= 를 이어 붙임 (i18n.js)

// 처음 들어온 주소에서 행사 번호. 없으면 0
function eventIdFromLocation(pathname, search) {
  var m = /^\/events\/(\d+)\/?$/.exec(pathname || "");
  if (m) return Number(m[1]);
  var id = Number(new URLSearchParams(search || "").get("event"));
  return id > 0 && Math.floor(id) === id ? id : 0;
}

// 지금 화면에 맞는 주소 (경로 + 검색 부분). id 가 없으면 첫 화면
function eventPath(id, route, lang) {
  var params = [];
  if (id && route) params.push("route=1");
  if (lang) params.push("lang=" + encodeURIComponent(lang));
  return (id ? "/events/" + id : "/") + (params.length ? "?" + params.join("&") : "");
}

// 공유 링크 = 그 행사 페이지 (언어 · 길찾기 표시는 붙이지 않음 — 받는 사람 화면은 받는 사람 언어로)
function eventShareLink(origin, id) {
  return origin + "/events/" + id;
}

// 탭 제목: 상세가 열려 있으면 "행사 이름 - 사이트 이름" (서버가 처음 그린 제목과 같은 모양)
function eventPageTitle(eventTitle, siteTitle) {
  return eventTitle ? eventTitle + " - " + siteTitle : siteTitle;
}

if (typeof module !== "undefined") {
  module.exports = {
    eventIdFromLocation: eventIdFromLocation,
    eventPath: eventPath,
    eventShareLink: eventShareLink,
    eventPageTitle: eventPageTitle,
  };
}
