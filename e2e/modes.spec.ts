import { expect, test } from '@playwright/test';
import { advance, fastForward, openGame, pause, state, watchConsole } from './helpers';

test('opens the menu at start and starts the Gauntlet from it', async ({ page }) => {
  const console = watchConsole(page);
  await openGame(page, '/?mode=menu&lang=en');
  const menu = page.getByTestId('menu');
  await expect(menu).toBeVisible();
  // The game waits behind the menu.
  const before = (await state(page)).tick;
  await page.waitForTimeout(300);
  expect((await state(page)).tick).toBe(before);

  await page.getByTestId('mode-gauntlet').click();
  await expect(menu).toBeHidden();
  await pause(page);
  await fastForward(page, 4000);
  const s = await state(page);
  expect(s.run.phase).toBe(2); // Fight
  expect(s.run.room).toBe(0);
  expect(s.run.enemies).toBeGreaterThan(0);
  expect(console.problems).toEqual([]);
});

test('a cleared Gauntlet room offers boons that can be picked by click', async ({ page }) => {
  await openGame(page, '/?mode=gauntlet&lang=en');
  await pause(page);
  await fastForward(page, 3500);
  await page.evaluate(() => window.__runeblade?.skipRoom());
  await fastForward(page, 2200);
  const boons = page.getByTestId('boons');
  await expect(boons).toBeVisible();
  await page.getByTestId('boon-1').click();
  await advance(page, 100);
  await expect(boons).toBeHidden();
  await fastForward(page, 1400);
  expect((await state(page)).run.room).toBe(1);
});

test('the Battleground runs rounds between four fighters with bots', async ({ page }) => {
  const console = watchConsole(page);
  await openGame(page, '/?mode=battleground&lang=en');
  await expect(page.getByTestId('scoreboard')).toBeVisible();
  await pause(page);
  let s = await state(page);
  expect(s.fighters).toBe(4);
  expect(s.versus.round).toBe(1);
  // Bots move on their own once the round starts.
  await fastForward(page, 2500);
  const start = await page.evaluate(() => window.__runeblade?.state().versus.phase);
  expect(start).toBe(2); // Fight
  // Within a simulated minute someone takes a round (the idle player is fair game).
  // Simulated without drawing each frame: software rendering on CI machines is slow.
  await page.evaluate(() => window.__runeblade?.fastForward(60_000));
  s = await state(page);
  expect(s.versus.wins.reduce((a, b) => a + b, 0)).toBeGreaterThan(0);
  expect(console.problems).toEqual([]);
});

test('Escape and the Menu chip open the menu; Resume goes back', async ({ page }) => {
  await openGame(page, '/?mode=training&lang=en');
  await page.getByTestId('menu-button').click();
  const menu = page.getByTestId('menu');
  await expect(menu).toBeVisible();
  await page.getByRole('button', { name: 'Resume' }).click();
  await expect(menu).toBeHidden();
  await page.keyboard.press('Escape');
  await expect(menu).toBeVisible();
  await page.keyboard.press('Escape');
  await expect(menu).toBeHidden();
});

test('settings open from the menu and keep their values', async ({ page }) => {
  await openGame(page, '/?mode=menu&lang=en');
  await page.getByTestId('settings-button').click();
  const panel = page.getByTestId('settings');
  await expect(panel).toBeVisible();
  await page.getByTestId('setting-music').fill('20');
  await page.getByRole('button', { name: 'Done' }).click();
  await expect(panel).toBeHidden();
  await page.reload();
  await page.waitForFunction(() => document.documentElement.dataset.ready === 'true');
  await page.getByTestId('settings-button').click();
  await expect(page.getByTestId('setting-music')).toHaveValue('20');
});
