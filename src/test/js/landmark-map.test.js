// 명소 지도 표시 시험: node --test src/test/js/
const test = require("node:test");
const assert = require("node:assert");
const { landmarkMarkerSvg, landmarksWithCoords, landmarkSafeUrl, landmarkKindKey } =
  require("../../main/resources/static/landmark-map.js");

test("명소 마커는 행사(동그라미)와 다른 둥근 네모", () => {
  const svg = landmarkMarkerSvg();
  assert.match(svg, /<rect [^>]*rx="6"/);
  assert.doesNotMatch(svg, /<circle/);
});

test("좌표 없는 곳 · 0 은 마커에서 뺌", () => {
  const list = [
    { name: "장안문", latitude: 37.29, longitude: 127.01 },
    { name: "용도", latitude: null, longitude: null },
    { name: "영점", latitude: 0, longitude: 0 },
  ];
  assert.deepStrictEqual(landmarksWithCoords(list).map((l) => l.name), ["장안문"]);
  assert.deepStrictEqual(landmarksWithCoords(null), []);
});

test("사진 · 원문 링크는 https 만", () => {
  assert.strictEqual(landmarkSafeUrl("https://www.swcf.or.kr/a.jpg"), "https://www.swcf.or.kr/a.jpg");
  assert.strictEqual(landmarkSafeUrl("http://x"), null);
  assert.strictEqual(landmarkSafeUrl("javascript:alert(1)"), null);
  assert.strictEqual(landmarkSafeUrl(null), null);
});

test("종류 → 번역 키", () => {
  assert.strictEqual(landmarkKindKey("수원화성"), "landmark.kindFortress");
  assert.strictEqual(landmarkKindKey("화성행궁"), "landmark.kindPalace");
  assert.strictEqual(landmarkKindKey("기타"), null);
});

test("명소 목록 순서: 수원화성 → 화성행궁 → 그 밖, 같은 종류는 이름 가나다순 (원본은 그대로)", () => {
  const { landmarkListOrder } = require("../../main/resources/static/landmark-map.js");
  const list = [
    { name: "유여택", kind: "화성행궁" },
    { name: "팔달문", kind: "수원화성" },
    { name: "기타", kind: "그 밖" },
    { name: "장안문", kind: "수원화성" },
    { name: "봉수당", kind: "화성행궁" },
  ];
  assert.deepStrictEqual(landmarkListOrder(list).map((l) => l.name), ["장안문", "팔달문", "봉수당", "유여택", "기타"]);
  assert.strictEqual(list[0].name, "유여택");
  assert.deepStrictEqual(landmarkListOrder(null), []);
});
