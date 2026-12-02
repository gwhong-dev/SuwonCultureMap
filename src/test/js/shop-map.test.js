const test = require("node:test");
const assert = require("node:assert");

const { shopKind, shopMarkerSvg, shopsWithCoords, shopImageUrl, shopPermalink, shopPostTiles, shopProfileUrl } =
  require("../../main/resources/static/shop-map.js");

test("종류별 이모지 · 번역 키, 모르는 종류는 기본값", () => {
  assert.strictEqual(shopKind("BAKERY").key, "shop.kindBakery");
  assert.strictEqual(shopKind("PUB").emoji, "🍺");
  assert.strictEqual(shopKind("ETC").key, null);
  assert.match(shopMarkerSvg("RESTAURANT"), /🍽/);
});

test("좌표 있는 가게만", () => {
  const list = [
    { name: "a", latitude: 37.2, longitude: 127.0 },
    { name: "b", latitude: null, longitude: 127.0 },
    { name: "c", latitude: 0, longitude: 0 },
  ];
  assert.deepStrictEqual(shopsWithCoords(list).map((s) => s.name), ["a"]);
  assert.deepStrictEqual(shopsWithCoords(undefined), []);
});

test("사진은 받아 둔 사진 · https 만", () => {
  assert.strictEqual(shopImageUrl("/media/insta/1789_ab.jpg"), "/media/insta/1789_ab.jpg");
  assert.strictEqual(shopImageUrl("https://cdn.example/a.jpg"), "https://cdn.example/a.jpg");
  assert.strictEqual(shopImageUrl("/media/insta/../x.jpg"), null);
  assert.strictEqual(shopImageUrl("javascript:alert(1)"), null);
  assert.strictEqual(shopImageUrl("http://cdn.example/a.jpg"), null);
});

test("원문 링크는 인스타그램만", () => {
  assert.ok(shopPermalink("https://www.instagram.com/p/AAA/"));
  assert.ok(shopPermalink("https://instagram.com/p/AAA/"));
  assert.strictEqual(shopPermalink("https://evil.com/instagram.com/"), null);
  assert.strictEqual(shopPermalink(null), null);
});

test("사진 · 원문 둘 다 있는 게시물만 칸으로", () => {
  const tiles = shopPostTiles([
    { imageUrl: "/media/insta/1.jpg", permalink: "https://www.instagram.com/p/A/" },
    { imageUrl: null, permalink: "https://www.instagram.com/p/B/" },
    { imageUrl: "/media/insta/3.jpg", permalink: "https://example.com/" },
  ]);
  assert.deepStrictEqual(tiles, [{ image: "/media/insta/1.jpg", href: "https://www.instagram.com/p/A/" }]);
  assert.deepStrictEqual(shopPostTiles(null), []);
});

test("프로필 주소는 올바른 아이디만", () => {
  assert.strictEqual(shopProfileUrl("suwon_bread"), "https://www.instagram.com/suwon_bread/");
  assert.strictEqual(shopProfileUrl("a/b"), null);
});
