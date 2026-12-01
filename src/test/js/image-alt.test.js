// 개선 5번 (11/26 조사): 화면의 모든 <img> 에 alt 가 있어야 함
// - alt 가 없으면 화면 읽기 프로그램이 사진 주소(파일 이름)를 읽음
// - 행사 사진은 바로 옆에 제목이 있어 꾸밈 그림 → alt="" (빈 값)로 건너뛰게 함
const test = require("node:test");
const assert = require("node:assert");
const fs = require("node:fs");
const path = require("node:path");

const STATIC = path.join(__dirname, "..", "..", "main", "resources", "static");
const read = (name) => fs.readFileSync(path.join(STATIC, name), "utf8");

// 파일 안 '<img ...>' 조각 (JS 문자열 · HTML 태그 모두)
function imgTags(src) {
  return src.match(/<img\b[^>]*>/g) || [];
}

// static 아래 모든 .js · .html (새 파일이 생겨도 자동으로 검사 — #277 검증 지적)
function staticFiles(dir, rel = "") {
  return fs.readdirSync(path.join(dir, rel), { withFileTypes: true }).flatMap((d) => {
    const r = path.posix.join(rel, d.name);
    if (d.isDirectory()) return staticFiles(dir, r);
    return /\.(js|html)$/.test(d.name) ? [r] : [];
  });
}
const FILES = staticFiles(STATIC);
const HAS_ALT = /(?<![\w-])alt=/; // data-alt= 같은 다른 속성은 alt 로 치지 않음

test("검사 대상에 주요 화면 파일이 들어 있음", () => {
  for (const f of ["js/index.js", "index.html", "mypage.html"]) assert.ok(FILES.includes(f), f);
});

for (const name of FILES) {
  test(name + " 의 <img> 는 모두 alt 를 가짐", () => {
    const missing = imgTags(read(name)).filter((tag) => !HAS_ALT.test(tag));
    assert.deepStrictEqual(missing, []);
  });
}

test("JS 로 만드는 img 요소도 alt 를 정함", () => {
  for (const name of FILES.filter((f) => f.endsWith(".js"))) {
    const js = read(name);
    const made = js.match(/(\w+) = document\.createElement\(["']img["']\)/g) || [];
    for (const line of made) {
      const v = line.match(/^(\w+) =/)[1];
      assert.match(js, new RegExp("\\b" + v + "\\.alt = "), name + ": " + v + ".alt 없음");
    }
  }
});

test("검사 규칙 자체: alt 없는 조각 · data-alt 만 있는 조각은 걸림", () => {
  const bad = imgTags('<img src="a.png"> <img data-alt="x" src="b"> <img alt="" src="c">').filter((t) => !HAS_ALT.test(t));
  assert.strictEqual(bad.length, 2);
});
