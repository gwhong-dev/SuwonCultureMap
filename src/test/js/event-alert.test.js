const test = require("node:test");
const assert = require("node:assert/strict");
const a = require("../../main/resources/static/event-alert.js");

test("앱 브리지가 있을 때만 알림 (웹 · 사파리는 null)", () => {
  const handler = { postMessage() {} };
  assert.equal(a.alertBridge({ webkit: { messageHandlers: { suwonAlert: handler } } }), handler);
  assert.equal(a.alertBridge({ webkit: { messageHandlers: {} } }), null);
  assert.equal(a.alertBridge({}), null);
});

test("하루 행사만 (여러 날 행사는 보류로 숨김)", () => {
  assert.equal(a.isSingleDayEvent({ startDate: "2026-12-05" }), true);
  assert.equal(a.isSingleDayEvent({ startDate: "2026-12-05", endDate: "2026-12-05" }), true);
  assert.equal(a.isSingleDayEvent({ startDate: "2026-12-05", endDate: "2026-12-07" }), false);
  assert.equal(a.isSingleDayEvent({}), false);
  assert.equal(a.isSingleDayEvent(null), false);
});

test("한국 시간 기준 시각", () => {
  assert.equal(a.kstTime("2026-12-05", 0, 9), Date.parse("2026-12-05T09:00:00+09:00"));
  assert.equal(a.kstTime("2026-12-05", -1, 20), Date.parse("2026-12-04T20:00:00+09:00"));
  assert.ok(Number.isNaN(a.kstTime("아무거나", 0, 9)));
});

test("당일 아침 9시 · 전날 저녁 8시, 지난 것은 빠짐", () => {
  const ev = { startDate: "2026-12-05" };
  const early = Date.parse("2026-12-01T12:00:00+09:00");
  assert.deepEqual(
    a.alertPresets(ev, early).map((p) => p.key),
    ["morning", "eve"],
  );
  const evening = Date.parse("2026-12-04T21:00:00+09:00"); // 전날 8시가 지남
  assert.deepEqual(
    a.alertPresets(ev, evening).map((p) => p.key),
    ["morning"],
  );
  assert.deepEqual(a.alertPresets(ev, Date.parse("2026-12-05T10:00:00+09:00")), []);
  assert.deepEqual(a.alertPresets({ startDate: "2026-12-05", endDate: "2026-12-06" }, early), []);
});

test("알림 시각 글자는 한국 시간", () => {
  assert.equal(a.alertTimeText(Date.parse("2026-12-05T09:00:00+09:00")), "12/5 09:00");
  assert.equal(a.alertTimeText(Date.parse("2026-12-04T20:30:00+09:00")), "12/4 20:30");
});

test("직접 정한 시각 읽기 · 기본값", () => {
  assert.equal(a.customAlertTime("2026-12-05T07:30"), Date.parse("2026-12-05T07:30:00+09:00"));
  assert.ok(Number.isNaN(a.customAlertTime("")));
  assert.ok(Number.isNaN(a.customAlertTime("2026-12-05")));
  assert.equal(a.datetimeLocalValue(Date.parse("2026-12-05T07:30:00+09:00")), "2026-12-05T07:30");
});
