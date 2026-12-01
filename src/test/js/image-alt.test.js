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

const FILES = ["js/index.js", "index.html", "about.html", "login.html", "mypage.html", "privacy.html"];

for (const name of FILES) {
  test(name + " 의 <img> 는 모두 alt 를 가짐", () => {
    const missing = imgTags(read(name)).filter((tag) => !/\balt=/.test(tag));
    assert.deepStrictEqual(missing, []);
  });
}

test("JS 로 만드는 img 요소도 alt 를 정함 (index.js)", () => {
  const js = read("js/index.js");
  const made = js.match(/var (\w+) = document\.createElement\("img"\);/g) || [];
  for (const line of made) {
    const name = line.match(/var (\w+) =/)[1];
    assert.match(js, new RegExp("\\b" + name + "\\.alt = "), name + ".alt 없음");
  }
});
