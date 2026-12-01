// 이 장소 행사 목록 시트 화면 시험 (12/02 확정 시안 2-A — docs/design/2026-12-02-map-place-list.md)
// 같은 장소 행사 4개 + 다른 장소 1개로 바꿔서: 띠 = 버튼 → 시트 열기 · 행 수 · 보는 중 → 행 누름 · Esc · 덮개로 닫기
// 캡처: E2E_SHOTS 폴더를 주면 띠 · 시트(밝게 · 어둡게) 그림을 남김 (시험 판정과는 무관)
const path = require("path");
const { test, expect, EVENTS, prepare } = require("./support");

const MOBILE = { width: 390, height: 844 }; // index.js mobileQuery = 1024px 이하
const SHOTS = process.env.E2E_SHOTS || "";

// support.js 의 가짜 행사 한 건을 본떠 장소 · 날짜만 바꿈 (같은 좌표 = 같은 마커 묶음)
function at(base, id, title, startOffset, endOffset) {
  const day = (n) => new Date(Date.now() + 9 * 3600 * 1000 + n * 86400 * 1000).toISOString().slice(0, 10);
  return { ...base, id, title, startDate: day(startOffset), endDate: day(endOffset) };
}

const PLACE = EVENTS[0]; // 화성행궁
// 시작일이 일부러 뒤섞인 순서 → 시트는 날짜순이어야 함
const GROUP = [
  at(PLACE, 9101, "행궁 셋째 공연", 1, 6),
  at(PLACE, 9102, "행궁 첫째 공연", -4, 3),
  at(PLACE, 9103, "행궁 넷째 공연 — 제목이 아주 길어서 한 줄에 다 들어가지 않는 행사", 2, 9),
  at(PLACE, 9104, "행궁 둘째 공연", -2, 4),
];
const GROUP_BY_DATE = ["행궁 첫째 공연", "행궁 둘째 공연", "행궁 셋째 공연", GROUP[2].title];
const OTHER = EVENTS[1]; // 수원시립미술관 1건

// 캡처 전: 올라오는 시트 · 카드 줄 등장 같은 끝나는 움직임이 다 끝날 때까지 (무한 반복 움직임은 뺌)
async function settle(page) {
  await page.evaluate(() =>
    Promise.all(
      document
        .getAnimations()
        .filter((a) => a.effect && a.effect.getComputedTiming().iterations !== Infinity)
        .map((a) => a.finished.catch(() => {})),
    ),
  );
}

async function openPlaceMap(page) {
  await prepare(page);
  // support.js 의 고정 3건 대신 (나중에 건 route 가 먼저 받음)
  await page.route("**/api/events", (route) => route.fulfill({ json: [...GROUP, OTHER] }));
  await page.goto("/");
  await page.locator('#tabBar [data-tab="map"]').click();
  await expect(page.locator("#previewStrip [data-event-id]")).toHaveCount(GROUP.length + 1);
  // 첫 카드가 다른 장소면 다음 카드로 넘겨 같은 장소 묶음까지 (띠는 2개 이상 장소에서만 보임)
  const band = page.locator("#previewPlaceBand");
  for (let i = 0; i < 5 && !(await band.isVisible()); i++) {
    await page.locator("#previewNext").click();
  }
  await expect(band).toBeVisible();
  return band;
}

test.describe("모바일 이 장소 행사 목록", () => {
  test.use({ viewport: MOBILE, hasTouch: true });

  test("띠 버튼 → 시트 열기 · 행 누름 · Esc · 덮개로 닫기", async ({ page }) => {
    const band = await openPlaceMap(page);
    const sheet = page.locator("#placeSheet");
    const dialog = page.getByRole("dialog");

    // 띠 = 버튼, "목록" 글자 · 팝업 속성
    await expect(band).toHaveJSProperty("tagName", "BUTTON");
    await expect(band).toContainText("목록");
    await expect(band).toContainText("/ 4");
    await expect(band).toHaveAttribute("aria-haspopup", "dialog");
    await expect(band).toHaveAttribute("aria-expanded", "false");
    await expect(band).toHaveAttribute("aria-label", /4/);
    const before = (await band.locator("strong").textContent()).trim(); // "1 / 4" 같은
    if (SHOTS) {
      await settle(page);
      await page.screenshot({ path: path.join(SHOTS, "place-band.png") });
    }

    // 열기: role=dialog, 행 수 = 묶음 크기, 날짜순, 보는 중 행 하나
    await band.click();
    await expect(sheet).toBeVisible();
    await expect(dialog).toBeVisible();
    await expect(band).toHaveAttribute("aria-expanded", "true");
    await expect(page.locator("#placeSheetTitle")).toHaveText(PLACE.place);
    await expect(page.locator("#placeSheetCount")).toContainText("4");
    const rows = page.locator("#placeSheetList .place-row");
    await expect(rows).toHaveCount(GROUP.length);
    await expect(page.locator("#placeSheetList .place-row-title")).toHaveText(GROUP_BY_DATE);
    const current = page.locator('#placeSheetList .place-row[aria-current="true"]');
    await expect(current).toHaveCount(1);
    await expect(current).toContainText("보는 중");
    const currentIndex = await rows.evaluateAll((els) => els.findIndex((el) => el.getAttribute("aria-current") === "true"));
    expect(before.startsWith(String(currentIndex + 1) + " ")).toBe(true);

    // 다른 행 누름 → 시트 닫히고 띠 숫자 · 보는 카드가 그 행사로
    const target = currentIndex === 2 ? 3 : 2;
    await rows.nth(target).click();
    await expect(sheet).toBeHidden();
    await expect(band).toHaveAttribute("aria-expanded", "false");
    await expect(band.locator("strong")).toHaveText(target + 1 + " / 4");

    // 다시 열면 보는 중이 옮겨 감 → Esc 로 닫힘
    await band.click();
    await expect(sheet).toBeVisible();
    await expect(rows.nth(target)).toHaveAttribute("aria-current", "true");
    await page.keyboard.press("Escape");
    await expect(sheet).toBeHidden();
    await expect(band.locator("strong")).toHaveText(target + 1 + " / 4"); // Esc 는 카드를 안 바꿈

    // 시트 열린 동안 ← → 는 뒤 카드 줄을 넘기지 않음
    await band.click();
    await expect(sheet).toBeVisible();
    await page.keyboard.press("ArrowRight");
    await expect(sheet).toBeVisible();
    // 덮개(시트 위 지도 쪽) 누름 → 닫힘, 카드 그대로
    await sheet.click({ position: { x: 195, y: 60 } });
    await expect(sheet).toBeHidden();
    await expect(band.locator("strong")).toHaveText(target + 1 + " / 4");

    // 보는 중 행을 누르면 그냥 닫힘 · ✕ 로 닫힘
    await band.click();
    await page.locator('#placeSheetList .place-row[aria-current="true"]').click();
    await expect(sheet).toBeHidden();
    await expect(band.locator("strong")).toHaveText(target + 1 + " / 4");
    await band.click();
    await page.locator("#placeSheetClose").click();
    await expect(sheet).toBeHidden();
    await expect(band).toBeFocused(); // 닫으면 띠로 초점

    if (SHOTS) {
      await band.click();
      await expect(sheet).toBeVisible();
      await settle(page);
      await page.screenshot({ path: path.join(SHOTS, "place-list-light.png") });
    }
  });

  test("뒤로 가기로 닫힘 · 지도 탭을 떠나면 닫힘", async ({ page }) => {
    const band = await openPlaceMap(page);
    const sheet = page.locator("#placeSheet");
    await band.click();
    await expect(sheet).toBeVisible();
    await page.goBack();
    await expect(sheet).toBeHidden();
    await expect(page.locator("#previewStrip [data-event-id]").first()).toBeVisible(); // 지도 탭에 그대로

    await band.click();
    await expect(sheet).toBeVisible();
    // 시트 덮개가 탭 막대를 가리므로 탭 이동은 코드로 (카드 줄을 다시 그려도 닫히는지)
    await page.locator('#tabBar [data-tab="home"]').dispatchEvent("click");
    await expect(sheet).toBeHidden();
  });

  test("움직임 줄이기: 시트가 올라오는 움직임 없이 바로 제자리", async ({ page }) => {
    await page.emulateMedia({ reducedMotion: "reduce" });
    const band = await openPlaceMap(page);
    await band.click();
    const panel = page.locator("#placeSheet .place-sheet");
    await expect(panel).toBeVisible();
    const style = await panel.evaluate((el) => {
      const cs = getComputedStyle(el);
      return { animation: cs.animationName, transition: cs.transitionDuration, bottom: el.getBoundingClientRect().bottom };
    });
    expect(style.animation).toBe("none");
    expect(style.transition).toBe("0s");
    expect(Math.round(style.bottom)).toBe(MOBILE.height); // 열리자마자 화면 아래에 붙어 있음
  });

  test("다크 테마: 시트 색이 테마 변수를 따름", async ({ page }) => {
    await page.emulateMedia({ colorScheme: "dark" });
    const band = await openPlaceMap(page);
    await band.click();
    const panel = page.locator("#placeSheet .place-sheet");
    await expect(panel).toBeVisible();
    const colors = await page.evaluate(() => {
      const css = (el, p) => getComputedStyle(el).getPropertyValue(p).trim();
      const root = document.documentElement;
      const panel = document.querySelector("#placeSheet .place-sheet");
      const cur = document.querySelector('#placeSheetList .place-row[aria-current="true"]');
      const probe = document.createElement("div");
      document.body.appendChild(probe);
      const resolve = (v) => {
        probe.style.color = "var(" + v + ")";
        return getComputedStyle(probe).color;
      };
      const out = {
        panelBg: getComputedStyle(panel).backgroundColor,
        bg: resolve("--bg"),
        surface: resolve("--surface"),
        rowBg: getComputedStyle(cur).backgroundColor,
        accentSoft: resolve("--accent-soft"),
        textVar: css(root, "--text"),
      };
      probe.remove();
      return out;
    });
    // 시트 바탕은 어두운 색 (밝은 흰색 하드코딩이 아님), 보는 중 행 = --accent-soft
    expect([colors.bg, colors.surface]).toContain(colors.panelBg);
    expect(colors.rowBg).toBe(colors.accentSoft);
    const [r, g, b] = colors.panelBg.match(/\d+/g).map(Number);
    expect(r + g + b).toBeLessThan(200);
    if (SHOTS) {
      await settle(page);
      await page.screenshot({ path: path.join(SHOTS, "place-list-dark.png") });
    }
  });
});
