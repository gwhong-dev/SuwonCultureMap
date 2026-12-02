// 명소(수원화성 · 화성행궁 시설물)를 메인 지도에 — 11/13 결정 docs/decisions/2026-11-13-foundation-api-scope.md ②
//  - 칩 줄의 '명소' 체크 칩(기본 꺼짐)을 켜면 /api/landmarks 를 한 번 받아 행사와 다른 모양(둥근 네모) 마커로 그림
//  - 마커를 누르면 명소 상세 창만 열림. 행사 카드 줄 · 목록 · 개수에는 섞지 않음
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

function drawLandmarkMarkers(targetMap, list) {
  clearLandmarkMarkers();
  var image = new kakao.maps.MarkerImage(landmarkMarkerSrc(), new kakao.maps.Size(30, 30));
  landmarksWithCoords(list).forEach(function (l) {
    var marker = new kakao.maps.Marker({
      position: new kakao.maps.LatLng(l.latitude, l.longitude),
      image: image,
      title: l.name,
      clickable: true,
      zIndex: -1, // 행사 마커가 위
    });
    marker.setMap(targetMap);
    kakao.maps.event.addListener(marker, "click", function () {
      openLandmarkModal(l);
    });
    landmarkState.markers.push(marker);
  });
}

// 칩을 누를 때: 켜기 → 받아서 그림 / 끄기 → 지움. onFail(메시지) = 토스트
function setLandmarksOn(targetMap, on, chip, onFail) {
  landmarkState.on = on;
  if (chip) {
    chip.setAttribute("aria-checked", on ? "true" : "false");
    chip.classList.toggle("active", on);
  }
  if (!on) {
    clearLandmarkMarkers();
    return;
  }
  fetchLandmarks().then(
    function (list) {
      if (landmarkState.on) drawLandmarkMarkers(targetMap, list);
    },
    function () {
      landmarkState.on = false;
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
  };
}
