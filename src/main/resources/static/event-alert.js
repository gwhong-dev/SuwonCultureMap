// 행사 알림 (앱 안에서만) — 12/02 요청 2번
//  - iOS 앱이 심어 둔 브리지 window.webkit.messageHandlers.suwonAlert 가 있을 때만 상세의 [🔔 알림] 단추를 보임 (사파리 · PC 웹은 숨김)
//  - 캘린더 단추 줄을 캘린더 25% · 알림 75% 로 나눔 (CSS .modal-actions.has-alert)
//  - 고르기: 당일 아침 9시 · 전날 저녁 8시 · 직접 정하기(날짜 + 시각). 행사 하나에 알림 하나 (다시 고르면 바꿈, 끄기 가능)
//  - 여러 날 행사는 언제 알릴지 아직 정하지 않아 단추를 숨김 (보류)
//  - 앱 쪽: SuwonCultureMap-ios EventAlert.swift (UNUserNotificationCenter 로컬 알림)
// 시험: node --test src/test/js/ (순수 함수만)

var ALERT_MORNING_HOUR = 9; // 당일 아침 9시
var ALERT_EVE_HOUR = 20; // 전날 저녁 8시

// 앱 브리지 (없으면 null = 웹 · 사파리)
function alertBridge(win) {
  var w = win || (typeof window !== "undefined" ? window : null);
  return (w && w.webkit && w.webkit.messageHandlers && w.webkit.messageHandlers.suwonAlert) || null;
}

// 하루 행사만 알림 (여러 날 행사는 보류)
function isSingleDayEvent(event) {
  return !!(event && event.startDate && (!event.endDate || event.endDate === event.startDate));
}

// "2026-12-05" + 일 수 · 시 → 한국 시간 그 시각 (ms)
function kstTime(dateText, dayOffset, hour) {
  var base = Date.parse(dateText + "T00:00:00+09:00");
  if (isNaN(base)) return NaN;
  return base + dayOffset * 86400000 + hour * 3600000;
}

// 고를 수 있는 알림 시각: 지금보다 뒤인 것만
function alertPresets(event, now) {
  if (!isSingleDayEvent(event)) return [];
  var list = [
    { key: "morning", at: kstTime(event.startDate, 0, ALERT_MORNING_HOUR) },
    { key: "eve", at: kstTime(event.startDate, -1, ALERT_EVE_HOUR) },
  ];
  return list.filter(function (p) {
    return p.at > now;
  });
}

// 알림 시각 글자 (한국 시간): "12/5 09:00"
function alertTimeText(ms) {
  var d = new Date(ms + 9 * 3600000); // UTC 값을 한국 시간으로 옮겨 읽음
  var hh = String(d.getUTCHours()).padStart(2, "0");
  var mm = String(d.getUTCMinutes()).padStart(2, "0");
  return d.getUTCMonth() + 1 + "/" + d.getUTCDate() + " " + hh + ":" + mm;
}

// <input type="datetime-local"> 값(한국 시간으로 봄) → ms. 형식이 틀리면 NaN
function customAlertTime(value) {
  if (!/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}$/.test(value || "")) return NaN;
  return Date.parse(value + ":00+09:00");
}

// ms → datetime-local 기본값 (한국 시간)
function datetimeLocalValue(ms) {
  var d = new Date(ms + 9 * 3600000);
  return d.toISOString().slice(0, 16);
}

// ===== 화면 (브라우저에서만) =====
var alertState = { list: null, event: null, lastFocus: null };

function alertT(key, params) {
  return typeof I18n !== "undefined" ? I18n.t(key, params) : key;
}

// 지금 걸린 알림 목록 {eventId: fireAt}
function loadAlertList() {
  var bridge = alertBridge();
  if (!bridge) return Promise.resolve({});
  if (alertState.list) return Promise.resolve(alertState.list);
  return bridge.postMessage({ action: "list" }).then(
    function (items) {
      var map = {};
      (items || []).forEach(function (it) {
        map[it.eventId] = it.fireAt;
      });
      alertState.list = map;
      return map;
    },
    function () {
      return {};
    },
  );
}

// 상세 창을 열 때: 단추 보이기 · 글자 (index.js openDetailModal)
function renderAlertButton(event) {
  var btn = document.getElementById("modalAlertBtn");
  var actions = btn && btn.parentNode;
  if (!btn) return;
  var show = !!alertBridge() && isSingleDayEvent(event);
  btn.hidden = !show;
  actions.classList.toggle("has-alert", show);
  if (!show) return;
  alertState.event = event;
  btn.textContent = alertT("alert.button");
  btn.onclick = function () {
    openAlertSheet(event);
  };
  loadAlertList().then(function (map) {
    if (alertState.event !== event) return; // 그새 다른 행사를 엶
    var at = map[event.id];
    btn.textContent = at ? alertT("alert.buttonSet", { time: alertTimeText(at) }) : alertT("alert.button");
    btn.classList.toggle("active", !!at);
  });
}

function openAlertSheet(event) {
  var sheet = document.getElementById("alertSheet");
  var now = Date.now();
  var presets = alertPresets(event, now);
  var list = document.getElementById("alertOptions");
  list.innerHTML = "";
  presets.forEach(function (p) {
    var b = document.createElement("button");
    b.type = "button";
    b.className = "alert-option";
    b.textContent = alertT("alert." + p.key, { time: alertTimeText(p.at) });
    b.addEventListener("click", function () {
      scheduleAlert(event, p.at);
    });
    list.appendChild(b);
  });
  var custom = document.getElementById("alertCustom");
  var start = kstTime(event.startDate, 0, ALERT_MORNING_HOUR);
  custom.value = datetimeLocalValue(start > now ? start : now + 3600000);
  custom.min = datetimeLocalValue(now);
  loadAlertList().then(function (map) {
    var at = map[event.id];
    var off = document.getElementById("alertOff");
    off.hidden = !at;
    document.getElementById("alertCurrent").textContent = at ? alertT("alert.current", { time: alertTimeText(at) }) : "";
  });
  alertState.lastFocus = document.activeElement;
  sheet.hidden = false;
  document.getElementById("alertClose").focus();
}

function closeAlertSheet() {
  var sheet = document.getElementById("alertSheet");
  if (!sheet || sheet.hidden) return;
  sheet.hidden = true;
  if (alertState.lastFocus && alertState.lastFocus.isConnected && alertState.lastFocus.focus) alertState.lastFocus.focus();
  alertState.lastFocus = null;
}

function alertToast(text) {
  if (typeof showToast === "function") showToast(text);
}

function eventAlertUrl(event) {
  return location.origin + "/events/" + encodeURIComponent(event.id);
}

function scheduleAlert(event, at) {
  if (!(at > Date.now())) {
    alertToast(alertT("alert.past"));
    return;
  }
  var place = typeof eventPlace === "function" ? eventPlace(event) : "";
  var day = event.startDate.slice(5).split("-"); // "12-05" → 12/5
  var body = Number(day[0]) + "/" + Number(day[1]);
  alertBridge()
    .postMessage({
      action: "schedule",
      eventId: event.id,
      title: event.title,
      body: [body, place].filter(Boolean).join(" · "),
      fireAt: at,
      url: eventAlertUrl(event),
    })
    .then(
      function () {
        if (alertState.list) alertState.list[event.id] = at;
        closeAlertSheet();
        alertToast(alertT("alert.done", { time: alertTimeText(at) }));
        renderAlertButton(event);
      },
      function (err) {
        var name = (err && err.message) || "";
        alertToast(alertT(name === "NotAllowedError" ? "alert.denied" : name === "InvalidStateError" ? "alert.past" : "alert.fail"));
      },
    );
}

function cancelAlert(event) {
  alertBridge()
    .postMessage({ action: "cancel", eventId: event.id })
    .then(function () {
      if (alertState.list) delete alertState.list[event.id];
      closeAlertSheet();
      alertToast(alertT("alert.cancelled"));
      renderAlertButton(event);
    });
}

function setupAlertSheet() {
  var sheet = document.getElementById("alertSheet");
  if (!sheet || !alertBridge()) return;
  document.getElementById("alertClose").addEventListener("click", closeAlertSheet);
  sheet.addEventListener("click", function (e) {
    if (e.target === sheet) closeAlertSheet();
  });
  document.addEventListener("keydown", function (e) {
    if (e.key === "Escape" && !sheet.hidden) closeAlertSheet();
  });
  document.getElementById("alertCustomSave").addEventListener("click", function () {
    if (alertState.event) scheduleAlert(alertState.event, customAlertTime(document.getElementById("alertCustom").value));
  });
  document.getElementById("alertOff").addEventListener("click", function () {
    if (alertState.event) cancelAlert(alertState.event);
  });
}

if (typeof module !== "undefined") {
  module.exports = {
    alertBridge: alertBridge,
    isSingleDayEvent: isSingleDayEvent,
    kstTime: kstTime,
    alertPresets: alertPresets,
    alertTimeText: alertTimeText,
    customAlertTime: customAlertTime,
    datetimeLocalValue: datetimeLocalValue,
  };
}
