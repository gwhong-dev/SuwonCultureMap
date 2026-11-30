// 행사별 주소 시험 (개선 28번) — /events/번호 읽기 · 만들기, 예전 ?event= 도 읽음
const test = require("node:test");
const assert = require("node:assert");
const fs = require("node:fs");
const path = require("node:path");
const { eventIdFromLocation, eventPath, eventShareLink, eventPageTitle } = require("../../main/resources/static/event-url.js");

const STATIC = path.join(__dirname, "../../main/resources/static");

test("처음 들어온 주소에서 행사 번호: /events/번호 · 예전 ?event=번호", () => {
  assert.strictEqual(eventIdFromLocation("/events/42", ""), 42);
  assert.strictEqual(eventIdFromLocation("/events/42/", "?route=1"), 42);
  assert.strictEqual(eventIdFromLocation("/", "?event=5&route=1"), 5);
  assert.strictEqual(eventIdFromLocation("/", ""), 0);
  assert.strictEqual(eventIdFromLocation("/events/abc", ""), 0);
  assert.strictEqual(eventIdFromLocation("/events/42/extra", ""), 0);
  assert.strictEqual(eventIdFromLocation("/", "?event=1.5"), 0);
  assert.strictEqual(eventIdFromLocation("/", "?event=-3"), 0);
});

test("지금 화면 주소: 상세 = /events/번호, 길찾기 ?route=1, 언어 ?lang= 이어 붙임", () => {
  assert.strictEqual(eventPath(null, false, null), "/");
  assert.strictEqual(eventPath(7, false, null), "/events/7");
  assert.strictEqual(eventPath(7, true, null), "/events/7?route=1");
  assert.strictEqual(eventPath(7, true, "ja"), "/events/7?route=1&lang=ja");
  assert.strictEqual(eventPath(null, false, "en"), "/?lang=en");
  assert.strictEqual(eventPath(null, true, null), "/"); // 행사 없이 route 만은 의미 없음
});

test("공유 링크 = 행사 페이지 주소 (언어 · 길찾기 표시 없음)", () => {
  assert.strictEqual(eventShareLink("https://suwonbible.com", 12), "https://suwonbible.com/events/12");
});

test("탭 제목: 상세가 열리면 '행사 이름 - 사이트 이름', 닫히면 사이트 이름", () => {
  assert.strictEqual(eventPageTitle("정조 특별전", "수원바이블 · 수원 문화지도"), "정조 특별전 - 수원바이블 · 수원 문화지도");
  assert.strictEqual(eventPageTitle("", "수원바이블 · 수원 문화지도"), "수원바이블 · 수원 문화지도");
});

test("첫 화면 HTML: event-url.js 를 index.js 보다 먼저 읽고, 링크는 /events/ 아래에서도 맞는 절대 주소", () => {
  const html = fs.readFileSync(path.join(STATIC, "index.html"), "utf8");
  assert.ok(html.indexOf('<script src="/event-url.js"></script>') < html.indexOf('<script src="/js/index.js"></script>'));
  assert.ok(html.includes('<link rel="canonical" href="https://suwonbible.com/" />'));
  // 상대 주소(href="login.html")는 /events/5 에서 /events/login.html 로 깨짐
  assert.deepStrictEqual(html.match(/(?:src|href)="(?![a-z]+:|\/|#)[^"]+"/g), null); // 빈 src="" (JS 가 채우는 그림) 은 뺌
  const js = fs.readFileSync(path.join(STATIC, "js/index.js"), "utf8");
  assert.ok(!/location\.href = "(?!\/|http)/.test(js), "index.js 의 이동 주소도 절대 주소");
  assert.ok(!js.includes('initialParams.get("event")'), "행사 번호는 eventIdFromLocation 으로만 읽음");
});
