// 명소(수원화성 · 화성행궁 시설물)를 메인 지도에 — 11/13 결정 docs/decisions/2026-11-13-foundation-api-scope.md ②
//  - 칩 줄의 '명소' 체크 칩(기본 꺼짐)을 켜면 /api/landmarks 를 한 번 받아 명소마다 그 사진을 동그란 마커로 그림
//    (12/02: 모두 같은 🏯 라 구분이 안 됨 → 명소 사진. 사진 없음 · 못 불러옴이면 🏯 둥근 네모)
//  - 켜면 '명소 목록' 칩이 함께 보임 → 하단 목록 창 (화성행궁 근처에 몰려 하나씩 누르기 어려움, 12/02)
//  - 마커 · 목록 행을 누르면 명소 상세 창만 열림. 행사 카드 줄 · 목록 · 개수에는 섞지 않음
//  - 좌표 없는 곳(재단 · 카카오 모두 못 찾은 8곳)은 마커 생략
// 시험: node --test src/test/js/ (순수 함수만)

var LANDMARK_COLOR = "#2f5d50"; // 행사 분류 색(파랑 · 빨강 · 보라 · 주황 · 회색)과 겹치지 않는 짙은 녹색

// 둥근 네모 + 🏯 (행사 마커는 동그라미)
function landmarkMarkerSvg() {
  return (
    '<svg xmlns="http://www.w3.org/2000/svg" width="30" height="30" viewBox="0 0 30 30">' +
    '<rect x="2" y="2" width="26" height="26" rx="6" fill="' + LANDMARK_COLOR + '" stroke="#fff" stroke-width="2"/>' +
    '<text x="15" y="20" font-size="14" text-anchor="middle">🏯</text>' +
    "</svg>"
  );
}

function landmarkMarkerSrc() {
  return "data:image/svg+xml;charset=UTF-8," + encodeURIComponent(landmarkMarkerSvg());
}

// 지도에 찍을 수 있는 명소만 (null · 0 · 숫자 아님 제외)
function landmarksWithCoords(list) {
  return (list || []).filter(function (l) {
    return typeof l.latitude === "number" && typeof l.longitude === "number" && l.latitude !== 0 && l.longitude !== 0;
  });
}

// 목록 순서: 수원화성 → 화성행궁 → 그 밖, 같은 종류 안에서는 이름 가나다순
var LANDMARK_KIND_ORDER = ["수원화성", "화성행궁"];
function landmarkListOrder(list) {
  function rank(kind) {
    var i = LANDMARK_KIND_ORDER.indexOf(kind);
    return i < 0 ? LANDMARK_KIND_ORDER.length : i;
  }
  return (list || []).slice().sort(function (a, b) {
    return rank(a.kind) - rank(b.kind) || String(a.name || "").localeCompare(String(b.name || ""), "ko");
  });
}

// 외부 주소는 https 만 (사진 · 원문 링크)
function landmarkSafeUrl(url) {
  return typeof url === "string" && /^https:\/\//.test(url) ? url : null;
}

// 종류 이름 번역 키 (데이터는 한글 '수원화성' · '화성행궁')
function landmarkKindKey(kind) {
  if (kind === "수원화성") return "landmark.kindFortress";
  if (kind === "화성행궁") return "landmark.kindPalace";
  return null;
}

// ===== 화면 (브라우저에서만) =====
var landmarkState = { on: false, list: null, loading: null, markers: [] };

function landmarkT(key) {
  return typeof I18n !== "undefined" ? I18n.t(key) : key;
}

function fetchLandmarks() {
  if (landmarkState.list) return Promise.resolve(landmarkState.list);
  if (!landmarkState.loading) {
    landmarkState.loading = fetch("/api/landmarks")
      .then(function (res) {
        if (!res.ok) throw new Error("landmarks " + res.status);
        return res.json();
      })
      .then(function (list) {
        landmarkState.list = list;
        return list;
      })
      .finally(function () {
        landmarkState.loading = null;
      });
  }
  return landmarkState.loading;
}

function clearLandmarkMarkers() {
  landmarkState.markers.forEach(function (m) {
    m.setMap(null);
  });
  landmarkState.markers = [];
}

// 명소 사진(또는 🏯) 하나 — 마커 · 목록 행이 같이 씀. 사진을 못 불러오면 🏯 로 바꿈
function landmarkPhotoImg(l, className) {
  var img = document.createElement("img");
  img.className = className;
  img.alt = "";
  img.decoding = "async";
  var photo = landmarkSafeUrl(l.imageUrl);
  img.src = photo || landmarkMarkerSrc();
  if (!photo) img.classList.add("lm-icon-only");
  else
    img.onerror = function () {
      img.onerror = null;
      img.src = landmarkMarkerSrc();
      img.classList.add("lm-icon-only");
    };
  return img;
}

// 사진 마커: 카카오 Marker 는 사진을 동그랗게 못 잘라서 CustomOverlay 에 버튼을 띄움 (키보드로도 누를 수 있게)
function drawLandmarkMarkers(targetMap, list) {
  clearLandmarkMarkers();
  landmarksWithCoords(list).forEach(function (l) {
    var pin = document.createElement("button");
    pin.type = "button";
    pin.className = "lm-pin";
    pin.title = l.name;
    pin.setAttribute("aria-label", l.name);
    pin.appendChild(landmarkPhotoImg(l, "lm-pin-img"));
    pin.addEventListener("click", function (e) {
      e.stopPropagation();
      openLandmarkModal(l);
    });
    var overlay = new kakao.maps.CustomOverlay({
      position: new kakao.maps.LatLng(l.latitude, l.longitude),
      content: pin,
      xAnchor: 0.5,
      yAnchor: 0.5,
      clickable: true, // 누름이 지도 클릭으로 넘어가지 않게
      zIndex: 0, // 행사 마커 강조(11) 보다 아래
    });
    overlay.setMap(targetMap);
    landmarkState.markers.push(overlay);
  });
}

// 칩을 누를 때: 켜기 → 받아서 그림 / 끄기 → 지움. onFail(메시지) = 토스트
function setLandmarksOn(targetMap, on, chip, onFail) {
  landmarkState.on = on;
  if (chip) {
    chip.setAttribute("aria-checked", on ? "true" : "false");
    chip.classList.toggle("active", on);
  }
  showLandmarkListChip(on);
  if (!on) {
    clearLandmarkMarkers();
    closeLandmarkSheet();
    return;
  }
  fetchLandmarks().then(
    function (list) {
      if (landmarkState.on) drawLandmarkMarkers(targetMap, list);
    },
    function () {
      landmarkState.on = false;
      showLandmarkListChip(false);
      if (chip) {
        chip.setAttribute("aria-checked", "false");
        chip.classList.remove("active");
      }
      if (onFail) onFail(landmarkT("landmark.loadFail"));
    },
  );
}

// 칩 줄에 넣을 '명소' 체크 칩
function buildLandmarkChip(targetMap, onFail) {
  var chip = document.createElement("button");
  chip.type = "button";
  chip.id = "landmarkChip";
  chip.className = "chip landmark-chip";
  chip.setAttribute("role", "checkbox");
  chip.setAttribute("aria-checked", landmarkState.on ? "true" : "false");
  chip.classList.toggle("active", landmarkState.on);
  var box = document.createElement("span");
  box.className = "landmark-check";
  box.setAttribute("aria-hidden", "true");
  var label = document.createElement("span");
  label.textContent = landmarkT("chip.landmark");
  chip.append(box, label);
  chip.addEventListener("click", function () {
    setLandmarksOn(targetMap, !landmarkState.on, chip, onFail);
  });
  return chip;
}

// ===== 명소 목록 (하단 창, 12/02) =====
//  '명소' 를 켰을 때만 보이는 '명소 목록' 칩 → 아래에서 올라오는 창 (높이 최대 60vh, 이 장소 행사 목록 시트와 같은 모양)
//  행: [사진 48] 이름 / 종류 · 관람 불가. 누르면 창을 닫고 지도를 그 명소로 옮긴 뒤 상세 창
var landmarkSheetMap = null;

function showLandmarkListChip(on) {
  var chip = document.getElementById("landmarkListChip");
  if (chip) chip.hidden = !on;
}

function buildLandmarkListChip(targetMap) {
  landmarkSheetMap = targetMap;
  var chip = document.createElement("button");
  chip.type = "button";
  chip.id = "landmarkListChip";
  chip.className = "chip landmark-list-chip";
  chip.hidden = !landmarkState.on;
  chip.setAttribute("aria-haspopup", "dialog");
  chip.setAttribute("aria-controls", "landmarkSheet");
  chip.textContent = landmarkT("landmark.list");
  chip.addEventListener("click", openLandmarkSheet);
  return chip;
}

function landmarkSheetShown() {
  var sheet = document.getElementById("landmarkSheet");
  return !!sheet && !sheet.hidden;
}

function openLandmarkSheet() {
  var sheet = document.getElementById("landmarkSheet");
  if (!sheet || !landmarkState.list || landmarkSheetShown()) return;
  var ordered = landmarkListOrder(landmarkState.list);
  document.getElementById("landmarkSheetCount").textContent =
    typeof I18n !== "undefined" ? I18n.t("landmark.listCount", { n: ordered.length }) : String(ordered.length);
  var ul = document.getElementById("landmarkSheetList");
  ul.innerHTML = "";
  ordered.forEach(function (l) {
    ul.appendChild(landmarkRowEl(l));
  });
  landmarkSheetLastFocus = document.activeElement;
  sheet.hidden = false;
  ul.scrollTop = 0;
  var first = ul.querySelector(".lm-row");
  (first || document.getElementById("landmarkSheetClose")).focus({ preventScroll: true });
}

var landmarkSheetLastFocus = null;

function closeLandmarkSheet() {
  var sheet = document.getElementById("landmarkSheet");
  if (!sheet || sheet.hidden) return;
  sheet.hidden = true;
  document.getElementById("landmarkSheetList").innerHTML = "";
  var back = landmarkSheetLastFocus;
  landmarkSheetLastFocus = null;
  if (back && back.isConnected && !back.hidden && back.focus) back.focus({ preventScroll: true });
}

function landmarkRowEl(l) {
  var li = document.createElement("li");
  var row = document.createElement("button");
  row.type = "button";
  row.className = "lm-row";
  row.appendChild(landmarkPhotoImg(l, "lm-row-img"));
  var body = document.createElement("span");
  body.className = "lm-row-body";
  var name = document.createElement("span");
  name.className = "lm-row-name";
  name.textContent = l.name;
  var sub = document.createElement("span");
  sub.className = "lm-row-sub";
  var kindKey = landmarkKindKey(l.kind);
  var parts = [kindKey ? landmarkT(kindKey) : l.kind || ""];
  if (l.nonPublic) parts.push(landmarkT("landmark.nonPublic"));
  sub.textContent = parts.filter(Boolean).join(" · ");
  body.append(name, sub);
  row.appendChild(body);
  row.addEventListener("click", function () {
    pickLandmarkRow(l);
  });
  li.appendChild(row);
  return li;
}

// 행을 누름 → 창 닫고 지도를 그 명소로 (좌표 있을 때만, 가깝게) → 상세 창. 상세를 닫으면 그 자리 지도가 보임
function pickLandmarkRow(l) {
  closeLandmarkSheet();
  if (landmarkSheetMap && landmarksWithCoords([l]).length) {
    try {
      if (landmarkSheetMap.getLevel() > 3) landmarkSheetMap.setLevel(3);
      landmarkSheetMap.panTo(new kakao.maps.LatLng(l.latitude, l.longitude));
    } catch (e) {} // 지도를 못 써도 상세는 열림
  }
  openLandmarkModal(l);
}

function setupLandmarkSheet() {
  var sheet = document.getElementById("landmarkSheet");
  if (!sheet) return;
  document.getElementById("landmarkSheetClose").addEventListener("click", closeLandmarkSheet);
  sheet.addEventListener("click", function (e) {
    if (e.target === sheet) closeLandmarkSheet(); // 덮개를 누르면 닫힘
  });
  document.addEventListener("keydown", function (e) {
    if (!landmarkSheetShown()) return;
    if (e.key === "Escape") {
      closeLandmarkSheet();
      return;
    }
    // 열린 동안 Tab 은 창 안에서만 (dialog-focus.js)
    if (e.key !== "Tab" || e.altKey || e.ctrlKey || e.metaKey || typeof tabTrapTarget !== "function") return;
    var target = tabTrapTarget(sheet.querySelector(".lm-sheet"), document.activeElement, e.shiftKey);
    if (!target) return;
    e.preventDefault();
    target.focus();
  });
}

// ===== 명소 상세 창 =====
var landmarkLastFocus = null;

function openLandmarkModal(l) {
  var modal = document.getElementById("landmarkModal");
  if (!modal) return;
  var img = document.getElementById("landmarkImage");
  var photo = landmarkSafeUrl(l.imageUrl);
  img.hidden = !photo;
  img.src = photo || "";
  img.alt = photo ? l.name : "";
  var kindKey = landmarkKindKey(l.kind);
  document.getElementById("landmarkKind").textContent = kindKey ? landmarkT(kindKey) : l.kind || "";
  document.getElementById("landmarkNonPublic").hidden = !l.nonPublic;
  document.getElementById("landmarkTitle").textContent = l.name;
  var history = document.getElementById("landmarkHistory");
  history.textContent = l.history || "";
  history.hidden = !l.history;
  var desc = document.getElementById("landmarkDesc");
  desc.textContent = l.description || "";
  desc.hidden = !l.description;
  var link = document.getElementById("landmarkLink");
  var href = landmarkSafeUrl(l.link);
  link.hidden = !href;
  link.href = href || "#";
  landmarkLastFocus = document.activeElement;
  modal.hidden = false;
  document.getElementById("landmarkClose").focus();
}

function closeLandmarkModal() {
  var modal = document.getElementById("landmarkModal");
  if (!modal || modal.hidden) return;
  modal.hidden = true;
  if (landmarkLastFocus && landmarkLastFocus.isConnected && landmarkLastFocus.focus) landmarkLastFocus.focus();
  landmarkLastFocus = null;
}

function setupLandmarkModal() {
  setupLandmarkSheet();
  var modal = document.getElementById("landmarkModal");
  if (!modal) return;
  document.getElementById("landmarkClose").addEventListener("click", closeLandmarkModal);
  modal.addEventListener("click", function (e) {
    if (e.target === modal) closeLandmarkModal(); // 덮개를 누르면 닫힘
  });
  document.addEventListener("keydown", function (e) {
    if (e.key === "Escape" && !modal.hidden) closeLandmarkModal();
  });
}

if (typeof module !== "undefined") {
  module.exports = {
    landmarkMarkerSvg: landmarkMarkerSvg,
    landmarksWithCoords: landmarksWithCoords,
    landmarkSafeUrl: landmarkSafeUrl,
    landmarkKindKey: landmarkKindKey,
    landmarkListOrder: landmarkListOrder,
  };
}
