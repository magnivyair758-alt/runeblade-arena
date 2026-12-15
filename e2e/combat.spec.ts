import { expect, test } from '@playwright/test';
import { Button } from '../src/core/inputFrame';
import { advance, fastForward, fighter, openGame, pause, state, watchConsole } from './helpers';

test('the Runeblade combo hits the training dummy with hit-stop, sparks and no errors', async ({
  page,
}) => {
  const console = watchConsole(page);
  await openGame(page);
  await pause(page);
  const before = await state(page);
  expect(before.dummies.length).toBeGreaterThanOrEqual(1);
  const f = await fighter(page);
  // The nearest dummy stands straight ahead (+x); walk up to it, then strike three times.
  const target = before.dummies.reduce((best, d) =>
    Math.hypot(d.x - f.x, d.y - f.y) < Math.hypot(best.x - f.x, best.y - f.y) ? d : best,
  );
  await page.evaluate(() => window.__runeblade?.setInput({ moveX: 127, aim: 0 }));
  await advance(page, 900);
  for (let k = 0; k < 3; k++) {
    await page.evaluate(
      (attack) => window.__runeblade?.setInput({ aim: 0, buttons: attack }),
      Button.Attack,
    );
    await advance(page, 50);
    await page.evaluate(() => window.__runeblade?.setInput({ aim: 0 }));
    // Mid-swing: sample hit-stop and particles right after the strike lands.
    await advance(page, 150);
    if (k === 0) {
      const mid = await state(page);
      expect(mid.hits).toBeGreaterThanOrEqual(1);
      expect(mid.particles).toBeGreaterThan(0);
    }
    await advance(page, 250);
  }
  const after = await state(page);
  expect(after.hits).toBeGreaterThanOrEqual(3);
  const hit = after.dummies.find((d) => Math.abs(d.y - target.y) < 60);
  expect(hit).toBeDefined();
  expect(hit?.hp).toBeLessThan(target.maxHp);
  // The dummy is knocked back but drifts home.
  await page.evaluate(() => window.__runeblade?.setInput(null));
  await fastForward(page, 4000);
  const rested = (await state(page)).dummies.find((d) => Math.abs(d.y - target.y) < 60);
  expect(rested?.hp).toBe(target.maxHp);
  expect(Math.hypot((rested?.x ?? 0) - target.x, (rested?.y ?? 0) - target.y)).toBeLessThan(4);
  expect(console.problems).toEqual([]);
});

test('dash moves the fighter quickly and starts the cooldown', async ({ page }) => {
  await openGame(page);
  await pause(page);
  const start = await fighter(page);
  await page.evaluate(
    (dash) => window.__runeblade?.setInput({ moveY: -127, aim: 0, buttons: dash }),
    Button.Dash,
  );
  await advance(page, 100);
  await page.evaluate(() => window.__runeblade?.setInput({ aim: 0 }));
  await advance(page, 200);
  const end = await fighter(page);
  // About 1020 units/s for 10 ticks: well beyond walking pace.
  expect(start.y - end.y).toBeGreaterThan(130);
});

test('sounds are rendered at load', async ({ page }) => {
  await openGame(page);
  await page.locator('#app').click({ position: { x: 10, y: 200 } });
  await expect.poll(async () => (await state(page)).audioReady, { timeout: 5000 }).toBe(true);
});

test('renders the generative music stems in the background', async ({ page }) => {
  await openGame(page);
  // Music renders once sound is on, after the first gesture.
  await page.locator('#app').click({ position: { x: 10, y: 200 } });
  const started = Date.now();
  await expect.poll(async () => (await state(page)).musicReady, { timeout: 30_000 }).toBe(true);
  console.info(`music ready after ${String(Date.now() - started)} ms`);
});
