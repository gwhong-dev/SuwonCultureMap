// 가게(수원 식당 · 술집 · 빵집)를 메인 지도에 — 12/02 결정 (PR 본문, 11/02 공식 계정만 결정을 대체)
//  - 칩 줄의 '가게' 체크 칩(기본 꺼짐)을 켜면 /api/shops 를 한 번 받아 마커로 그림
//  - 마커를 누르면 가게 창: 최근 인스타 게시물 사진(썸네일) 격자, 사진을 누르면 인스타 원문으로
//  - 캡션 · 스토리는 보여 주지 않음. 등록은 홍경우가 고른 가게 비즈니스 계정만 (shop 표)
// 시험: node --test src/test/js/ (순수 함수만)

var SHOP_COLOR = "#8a4b2a"; // 명소(짙은 녹색) · 행사 분류 색과 겹치지 않는 갈색

var SHOP_KINDS = {
  RESTAURANT: { emoji: "🍽", key: "shop.kindRestaurant" },
  PUB: { emoji: "🍺", key: "shop.kindPub" },
  BAKERY: { emoji: "🥐", key: "shop.kindBakery" },
};

function shopKind(kind) {
  return SHOP_KINDS[kind] || { emoji: "🏠", key: null };
}

// 물방울 모양 + 종류 이모지 (행사는 동그라미, 명소는 둥근 네모)
function shopMarkerSvg(kind) {
  return (
    '<svg xmlns="http://www.w3.org/2000/svg" width="30" height="36" viewBox="0 0 30 36">' +
    '<path d="M15 34C15 34 3 21 3 13a12 12 0 0 1 24 0c0 8-12 21-12 21z" fill="' + SHOP_COLOR +
    '" stroke="#fff" stroke-width="2"/>' +
    '<text x="15" y="18" font-size="12" text-anchor="middle">' + shopKind(kind).emoji + "</text>" +
    "</svg>"
  );
}

function shopMarkerSrc(kind) {
  return "data:image/svg+xml;charset=UTF-8," + encodeURIComponent(shopMarkerSvg(kind));
}

function shopsWithCoords(list) {
  return (list || []).filter(function (s) {
    return typeof s.latitude === "number" && typeof s.longitude === "number" && s.latitude !== 0 && s.longitude !== 0;
  });
}

// 사진: 받아 둔 사진(/media/insta/...) 또는 https 만
function shopImageUrl(url) {
  if (typeof url !== "string") return null;
  if (/^\/media\/insta\/[A-Za-z0-9_-]+\.jpg$/.test(url)) return url;
  return /^https:\/\//.test(url) ? url : null;
}

// 원문 링크: 인스타그램 주소만
function shopPermalink(url) {
  return typeof url === "string" && /^https:\/\/(www\.)?instagram\.com\//.test(url) ? url : null;
}

// 창에 그릴 게시물 (사진 · 원문 둘 다 있는 것만)
function shopPostTiles(posts) {
  return (posts || [])
    .map(function (p) {
      return { image: shopImageUrl(p.imageUrl), href: shopPermalink(p.permalink) };
    })
    .filter(function (t) {
      return t.image && t.href;
    });
}

function shopProfileUrl(username) {
  return typeof username === "string" && /^[A-Za-z0-9._]{1,30}$/.test(username)
    ? "https://www.instagram.com/" + username + "/"
    : null;
}

// ===== 화면 (브라우저에서만) =====
var shopState = { on: false, list: null, loading: null, markers: [] };

function shopT(key, vars) {
  return typeof I18n !== "undefined" ? I18n.t(key, vars) : key;
}

function fetchShops() {
  if (shopState.list) return Promise.resolve(shopState.list);
  if (!shopState.loading) {
    shopState.loading = fetch("/api/shops")
      .then(function (res) {
        if (!res.ok) throw new Error("shops " + res.status);
        return res.json();
      })
      .then(function (list) {
        shopState.list = list;
        return list;
      })
      .finally(function () {
        shopState.loading = null;
      });
  }
  return shopState.loading;
}

function clearShopMarkers() {
  shopState.markers.forEach(function (m) {
    m.setMap(null);
  });
  shopState.markers = [];
}

function drawShopMarkers(targetMap, list) {
  clearShopMarkers();
  shopsWithCoords(list).forEach(function (s) {
    var marker = new kakao.maps.Marker({
      position: new kakao.maps.LatLng(s.latitude, s.longitude),
      image: new kakao.maps.MarkerImage(shopMarkerSrc(s.kind), new kakao.maps.Size(30, 36)),
      title: s.name,
      clickable: true,
      zIndex: -1, // 행사 마커가 위
    });
    marker.setMap(targetMap);
    kakao.maps.event.addListener(marker, "click", function () {
      openShopModal(s);
    });
    shopState.markers.push(marker);
  });
}

function setShopChip(chip, on) {
  if (!chip) return;
  chip.setAttribute("aria-checked", on ? "true" : "false");
  chip.classList.toggle("active", on);
}

// 칩을 누를 때: 켜기 → 받아서 그림 (가게가 없으면 토스트) / 끄기 → 지움
function setShopsOn(targetMap, on, chip, onNotice) {
  shopState.on = on;
  setShopChip(chip, on);
  if (!on) {
    clearShopMarkers();
    return;
  }
  fetchShops().then(
    function (list) {
      if (!shopState.on) return;
      drawShopMarkers(targetMap, list);
      if (shopsWithCoords(list).length === 0 && onNotice) onNotice(shopT("shop.empty"));
    },
    function () {
      shopState.on = false;
      setShopChip(chip, false);
      if (onNotice) onNotice(shopT("shop.loadFail"));
    },
  );
}

// 칩 줄에 넣을 '가게' 체크 칩 (명소 칩과 같은 체크 모양)
function buildShopChip(targetMap, onNotice) {
  var chip = document.createElement("button");
  chip.type = "button";
  chip.id = "shopChip";
  chip.className = "chip landmark-chip";
  chip.setAttribute("role", "checkbox");
  setShopChip(chip, shopState.on);
  var box = document.createElement("span");
  box.className = "landmark-check";
  box.setAttribute("aria-hidden", "true");
  var label = document.createElement("span");
  label.textContent = shopT("chip.shop");
  chip.append(box, label);
  chip.addEventListener("click", function () {
    setShopsOn(targetMap, !shopState.on, chip, onNotice);
  });
  return chip;
}

// ===== 가게 창 =====
var shopLastFocus = null;

function openShopModal(s) {
  var modal = document.getElementById("shopModal");
  if (!modal) return;
  var kind = shopKind(s.kind);
  document.getElementById("shopKind").textContent = kind.key ? shopT(kind.key) : "";
  document.getElementById("shopTitle").textContent = s.name;
  var addr = document.getElementById("shopAddress");
  addr.textContent = s.address || "";
  addr.hidden = !s.address;

  var grid = document.getElementById("shopPosts");
  grid.replaceChildren();
  var tiles = shopPostTiles(s.posts);
  tiles.forEach(function (t, i) {
    var a = document.createElement("a");
    a.className = "shop-post";
    a.href = t.href;
    a.target = "_blank";
    a.rel = "noopener";
    a.setAttribute("aria-label", shopT("shop.postLabel", { n: i + 1 }));
    var img = document.createElement("img");
    img.src = t.image;
    img.alt = "";
    img.loading = "lazy";
    a.appendChild(img);
    grid.appendChild(a);
  });
  grid.hidden = tiles.length === 0;
  document.getElementById("shopNoPosts").hidden = tiles.length > 0;

  var profile = document.getElementById("shopProfile");
  var href = shopProfileUrl(s.instagramUsername);
  profile.hidden = !href;
  profile.href = href || "#";

  shopLastFocus = document.activeElement;
  modal.hidden = false;
  document.getElementById("shopClose").focus();
}

function closeShopModal() {
  var modal = document.getElementById("shopModal");
  if (!modal || modal.hidden) return;
  modal.hidden = true;
  if (shopLastFocus && shopLastFocus.isConnected && shopLastFocus.focus) shopLastFocus.focus();
  shopLastFocus = null;
}

function setupShopModal() {
  var modal = document.getElementById("shopModal");
  if (!modal) return;
  document.getElementById("shopClose").addEventListener("click", closeShopModal);
  modal.addEventListener("click", function (e) {
    if (e.target === modal) closeShopModal();
  });
  document.addEventListener("keydown", function (e) {
    if (e.key === "Escape" && !modal.hidden) closeShopModal();
  });
}

if (typeof module !== "undefined") {
  module.exports = {
    shopKind: shopKind,
    shopMarkerSvg: shopMarkerSvg,
    shopsWithCoords: shopsWithCoords,
    shopImageUrl: shopImageUrl,
    shopPermalink: shopPermalink,
    shopPostTiles: shopPostTiles,
    shopProfileUrl: shopProfileUrl,
  };
}
