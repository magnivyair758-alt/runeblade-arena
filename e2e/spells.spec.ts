import { expect, test, type Page } from '@playwright/test';
import { Button } from '../src/core/inputFrame';
import { advance, fastForward, openGame, pause, state, watchConsole } from './helpers';

/** Presses a button for one frame while aiming at `aim` (angle units), then lets go. */
async function cast(page: Page, button: number, aim: number): Promise<void> {
  await page.evaluate(
    ([b, a]) => window.__runeblade?.setInput({ aim: a, buttons: b }),
    [button, aim],
  );
  await advance(page, 1000 / 60);
  await page.evaluate((a) => window.__runeblade?.setInput({ aim: a }), aim);
}

test('Ignition: a Fireball into the oiled dummy explodes, with no console errors', async ({
  page,
}) => {
  const console = watchConsole(page);
  await openGame(page);
  await pause(page);
  await page.evaluate(() => {
    window.__runeblade?.setLoadout(1);
    window.__runeblade?.place(940, 470);
  });
  expect((await state(page)).loadout).toBe('elementalist');
  await advance(page, 100);
  await cast(page, Button.Spell1, 32768);
  await advance(page, 300);
  expect((await state(page)).projectiles).toBeGreaterThan(0);
  await advance(page, 900);
  const s = await state(page);
  expect(s.casts).toBeGreaterThanOrEqual(1);
  expect(s.reactions).toContain(1);
  // Let the explosion, smoke and scorch play out on screen.
  await advance(page, 1500);
  expect(console.problems).toEqual([]);
});

test('Conduction: Tidal Wave, then Chain Lightning, on the trio of dummies', async ({ page }) => {
  const console = watchConsole(page);
  await openGame(page);
  await pause(page);
  await page.evaluate(() => {
    window.__runeblade?.setLoadout(2);
    window.__runeblade?.place(1200, 720);
  });
  await advance(page, 100);
  await cast(page, Button.Spell2, 0);
  await advance(page, 850);
  await cast(page, Button.Spell1, 0);
  await advance(page, 500);
  expect((await state(page)).reactions).toContain(2);
  expect(console.problems).toEqual([]);
});

test('the ultimate charges in Training and Blade Tempest takes effect', async ({ page }) => {
  await openGame(page);
  await pause(page);
  await fastForward(page, 4200);
  expect((await state(page)).ultimate).toBe(100);
  const before = (await state(page)).casts;
  await cast(page, Button.Ultimate, 0);
  await advance(page, 400);
  const s = await state(page);
  expect(s.casts).toBe(before + 1);
  expect(s.ultimate).toBe(0);
});

test.describe('touch spells', () => {
  test.skip(({ isMobile }) => !isMobile, 'touch input');

  test('a tap on a spell button quick-casts it', async ({ page }) => {
    const console = watchConsole(page);
    await openGame(page);
    await pause(page);
    await page.evaluate(() => window.__runeblade?.setLoadout(1));
    await advance(page, 100);
    const viewport = page.viewportSize();
    if (!viewport) throw new Error('no viewport');
    // The first spell button sits left of and slightly above Attack (touchButtons.ts layout).
    const ax = viewport.width - 24 - 44;
    const ay = viewport.height - 22 - 44;
    const sx = ax + Math.cos((200 * Math.PI) / 180) * 100;
    const sy = ay + Math.sin((200 * Math.PI) / 180) * 100;
    const cdp = await page.context().newCDPSession(page);
    await cdp.send('Input.dispatchTouchEvent', {
      type: 'touchStart',
      touchPoints: [{ x: sx, y: sy, id: 3 }],
    });
    await advance(page, 50);
    await cdp.send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] });
    await advance(page, 400);
    expect((await state(page)).casts).toBeGreaterThanOrEqual(1);
    expect(console.problems).toEqual([]);
  });
});
