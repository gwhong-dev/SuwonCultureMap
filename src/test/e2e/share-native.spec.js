// 공유 시트의 '다른 앱으로 공유' 버튼 시험 (iOS 앱 · 모바일 브라우저의 기기 공유 창)
// navigator.share 가 없으면 버튼이 숨고, 있으면 보이며 제목 · 주소를 넘기고, 닫으면(AbortError) 시트는 그대로 · 성공하면 닫힘
// 캡처: E2E_SHOTS 폴더를 주면 버튼이 보이는 공유 시트 그림을 남김 (시험 판정과는 무관)
const path = require("path");
const { test, expect, openMobileMap } = require("./support");

const MOBILE = { width: 390, height: 844 };
const SHOTS = process.env.E2E_SHOTS || "";

// 기기 공유를 흉내: 넘긴 값을 window.__shared 에 모으고, window.__shareResult 대로 성공 · 취소
async function fakeShare(page) {
  await page.addInitScript(() => {
    window.__shared = [];
    window.__shareResult = "ok";
    Object.defineProperty(Navigator.prototype, "share", {
      configurable: true,
      value: function (data) {
        window.__shared.push(data);
        if (window.__shareResult === "abort") return Promise.reject(new DOMException("닫음", "AbortError"));
        if (window.__shareResult === "fail") return Promise.reject(new DOMException("막힘", "NotAllowedError"));
        return Promise.resolve();
      },
    });
  });
}

async function openShare(page) {
  await openMobileMap(page);
  const card = page.locator("#previewStrip [data-event-id]").first();
  const title = await card.getAttribute("aria-label");
  await card.click();
  await expect(page.locator("#detailModal")).toBeVisible();
  await page.locator("#detailShareBtn").click();
  await expect(page.locator("#shareSheet")).toBeVisible();
  return title;
}

test.describe("다른 앱으로 공유", () => {
  test.use({ viewport: MOBILE, hasTouch: true });

  test("navigator.share 가 없으면 버튼이 숨음", async ({ page }) => {
    await page.addInitScript(() => {
      delete Navigator.prototype.share;
    });
    await openShare(page);
    await expect(page.locator("#shareNativeBtn")).toBeHidden();
    await expect(page.locator("#shareCopyBtn")).toBeVisible();
  });

  test("있으면 보이고, 취소는 시트 유지 · 실패는 안내 · 성공은 닫힘", async ({ page }) => {
    await fakeShare(page);
    const title = await openShare(page);
    const btn = page.locator("#shareNativeBtn");
    await expect(btn).toBeVisible();
    if (SHOTS) {
      // 올라오는 시트 움직임이 끝난 뒤 캡처
      await page.evaluate(() => Promise.all(document.getAnimations().map((a) => a.finished.catch(() => {}))));
      await page.waitForTimeout(400);
      await page.screenshot({ path: path.join(SHOTS, "share-native.png") });
    }

    await page.evaluate(() => (window.__shareResult = "abort"));
    await btn.click();
    await expect.poll(() => page.evaluate(() => window.__shared.length)).toBe(1);
    const shared = await page.evaluate(() => window.__shared[0]);
    expect(shared.title).toBe(title);
    expect(shared.url).toMatch(/^https?:\/\//);
    await expect(page.locator("#shareSheet")).toBeVisible();

    await page.evaluate(() => (window.__shareResult = "fail"));
    await btn.click();
    await expect(page.locator("#toast, .toast").first()).toBeVisible();
    await expect(page.locator("#shareSheet")).toBeVisible();

    await page.evaluate(() => (window.__shareResult = "ok"));
    await btn.click();
    await expect(page.locator("#shareSheet")).toBeHidden();
  });
});
