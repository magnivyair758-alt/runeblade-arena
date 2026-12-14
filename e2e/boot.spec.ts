import { expect, test } from '@playwright/test';
import { advance, openGame, pause, state, watchConsole } from './helpers';

test('boots into the arena with WebGL and no console errors or warnings', async ({ page }) => {
  const console = watchConsole(page);
  await openGame(page);
  const first = await state(page);
  expect(first.renderer).toBe('webgl');
  expect(first.fighter).not.toBeNull();
  await expect(page.locator('#stage canvas')).toBeVisible();
  await expect(page.locator('link[rel="icon"]')).toHaveAttribute('href', /^data:image\/svg\+xml/);

  await page.waitForTimeout(500);
  expect((await state(page)).tick).toBeGreaterThan(first.tick);
  expect(console.problems).toEqual([]);
});

test('runs the simulation at 60 ticks per simulated second', async ({ page }) => {
  await openGame(page);
  await pause(page);
  const before = (await state(page)).tick;
  await advance(page, 1000);
  expect((await state(page)).tick - before).toBe(60);
});

test('keeps the fixed 1920x1080 view and adds borders on other aspect ratios', async ({ page }) => {
  await openGame(page);
  const s = await state(page);
  const viewport = page.viewportSize();
  expect(viewport).not.toBeNull();
  if (!viewport) return;
  expect(s.view.w / s.view.scale).toBeCloseTo(1920, 3);
  expect(s.view.h / s.view.scale).toBeCloseTo(1080, 3);
  expect(s.view.x * 2 + s.view.w).toBeCloseTo(viewport.width, 3);
});

test('recovers from a lost WebGL context', async ({ page }) => {
  const console = watchConsole(page, [/CONTEXT_LOST_WEBGL/, /context lost/i]);
  await openGame(page);
  const restored = await page.evaluate(() => window.__runeblade?.loseContext(250));
  expect(restored).toBe(true);
  const after = await state(page);
  expect(after.contextLosses).toBe(1);
  await page.waitForTimeout(400);
  expect((await state(page)).tick).toBeGreaterThan(after.tick);
  expect(console.problems).toEqual([]);
});
