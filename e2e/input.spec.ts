import { expect, test } from '@playwright/test';
import { advance, fighter, openGame, pause, state, watchConsole } from './helpers';

test.describe('keyboard and mouse', () => {
  test.skip(({ isMobile }) => isMobile, 'desktop input');

  test('WASD moves the fighter at the tuned speed', async ({ page }) => {
    const console = watchConsole(page);
    await openGame(page);
    await page.locator('#app').click({ position: { x: 10, y: 300 } });
    await pause(page);
    const start = await fighter(page);
    await page.keyboard.down('KeyD');
    await advance(page, 500);
    await page.keyboard.up('KeyD');
    const end = await fighter(page);
    // 0.5 s at 260 units/s, minus about 14 units spent accelerating.
    expect(end.x - start.x).toBeGreaterThan(110);
    expect(end.x - start.x).toBeLessThan(130);
    expect(Math.abs(end.y - start.y)).toBeLessThan(1e-9);
    expect((await state(page)).device).toBe('keyboardMouse');
    expect(console.problems).toEqual([]);
  });

  test('the mouse aims from the fighter toward the cursor', async ({ page }) => {
    await openGame(page);
    await pause(page);
    const s = await state(page);
    const f = await fighter(page);
    const sx = s.view.x + s.view.w / 2 + (f.x - s.camera.x) * s.view.scale;
    const sy = s.view.y + s.view.h / 2 + (f.y - s.camera.y) * s.view.scale;
    await page.mouse.move(sx - 200, sy - 20);
    await page.mouse.move(sx - 220, sy - 20);
    await advance(page, 50);
    const left = (await fighter(page)).aim;
    // Pointing left: about half a turn (32768 units).
    expect(Math.abs(left - 32768)).toBeLessThan(4000);
    await page.mouse.move(sx + 20, sy + 260);
    await advance(page, 50);
    const down = (await fighter(page)).aim;
    expect(Math.abs(down - 16384)).toBeLessThan(4000);
  });

  test('a gamepad moves the fighter and becomes the active device', async ({ page }) => {
    await page.addInitScript(() => {
      const buttons = Array.from({ length: 17 }, () => ({
        pressed: false,
        touched: false,
        value: 0,
      }));
      const pad = {
        id: 'Test Pad (STANDARD GAMEPAD)',
        index: 0,
        connected: true,
        mapping: 'standard',
        timestamp: 1,
        axes: [0, 0, 0, 0],
        buttons,
      };
      Object.defineProperty(window, '__pad', { value: pad });
      navigator.getGamepads = () => [pad as unknown as Gamepad];
    });
    await openGame(page);
    await pause(page);
    const start = await fighter(page);
    await page.evaluate(() => {
      (window as unknown as { __pad: { axes: number[] } }).__pad.axes = [0, 1, 0, 0];
    });
    await advance(page, 500);
    const end = await fighter(page);
    expect(end.y - start.y).toBeGreaterThan(110);
    expect((await state(page)).device).toBe('gamepad');
    await expect(page.locator('.hint')).toContainText('L');
  });
});

test.describe('touch', () => {
  test.skip(({ isMobile }) => !isMobile, 'touch input');

  test('the floating joystick moves the fighter and ignores a second finger', async ({ page }) => {
    const console = watchConsole(page);
    await openGame(page);
    await pause(page);
    const viewport = page.viewportSize();
    if (!viewport) throw new Error('no viewport');
    const cdp = await page.context().newCDPSession(page);
    const thumb = { x: viewport.width * 0.2, y: viewport.height * 0.6, id: 1 };
    await cdp.send('Input.dispatchTouchEvent', { type: 'touchStart', touchPoints: [thumb] });
    await cdp.send('Input.dispatchTouchEvent', {
      type: 'touchMove',
      touchPoints: [{ ...thumb, x: thumb.x + 70 }],
    });
    // A second finger on the right half must not steal the joystick.
    const other = { x: viewport.width * 0.8, y: viewport.height * 0.5, id: 2 };
    await cdp.send('Input.dispatchTouchEvent', {
      type: 'touchStart',
      touchPoints: [{ ...thumb, x: thumb.x + 70 }, other],
    });
    await cdp.send('Input.dispatchTouchEvent', {
      type: 'touchMove',
      touchPoints: [
        { ...thumb, x: thumb.x + 70 },
        { ...other, y: other.y - 120 },
      ],
    });
    const start = await fighter(page);
    await advance(page, 500);
    const end = await fighter(page);
    expect(end.x - start.x).toBeGreaterThan(110);
    expect(Math.abs(end.y - start.y)).toBeLessThan(1);
    expect((await state(page)).device).toBe('touch');
    await cdp.send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] });
    await advance(page, 300);
    const stopped = await fighter(page);
    expect(Math.hypot(stopped.vx, stopped.vy)).toBe(0);
    expect(console.problems).toEqual([]);
  });

  test('shows the rotate screen in portrait', async ({ page }) => {
    await page.setViewportSize({ width: 412, height: 915 });
    await openGame(page);
    await expect(page.locator('#rotate')).toBeVisible();
    await expect(page.locator('#rotate .rotate-text')).toHaveText(/sideways|לרוחב/);
  });
});

test('switches to Hebrew right to left instantly and remembers it', async ({ page }) => {
  await openGame(page, '/?lang=en');
  await expect(page.locator('html')).toHaveAttribute('dir', 'ltr');
  await page.getByRole('button', { name: 'Language' }).click();
  await expect(page.locator('html')).toHaveAttribute('dir', 'rtl');
  await expect(page.locator('html')).toHaveAttribute('lang', 'he');
  await expect(page.locator('.hint')).toContainText(/תזוזה|גררו/);
  await expect(page).toHaveTitle('זירת להב הרונות');
  await openGame(page, '/');
  await expect(page.locator('html')).toHaveAttribute('dir', 'rtl');
});
