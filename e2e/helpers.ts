import { expect, type Page } from '@playwright/test';
import type { TestState } from '../src/debug/testHooks';

/**
 * Messages from the software WebGL used by headless Chromium (SwiftShader), not from the game.
 * Real GPUs never print them.
 */
const ENVIRONMENT_NOISE = [/GL Driver Message/, /GPU stall due to ReadPixels/];

export interface ConsoleWatch {
  /** Errors and warnings that came from the game. */
  readonly problems: string[];
}

/** Records console errors, warnings and uncaught exceptions for a page. */
export function watchConsole(page: Page, allow: readonly RegExp[] = []): ConsoleWatch {
  const problems: string[] = [];
  const ignored = [...ENVIRONMENT_NOISE, ...allow];
  page.on('console', (message) => {
    const type = message.type();
    if (type !== 'error' && type !== 'warning') return;
    const text = message.text();
    if (ignored.some((pattern) => pattern.test(text))) return;
    problems.push(`[${type}] ${text}`);
  });
  page.on('pageerror', (error) => problems.push(`[pageerror] ${error.message}`));
  return { problems };
}

/** Opens the game and waits until it has booted and rendered. */
export async function openGame(page: Page, path = '/'): Promise<void> {
  // Straight into Training unless the test asks for something else (the menu opens otherwise).
  const url = path.includes('mode=')
    ? path
    : `${path}${path.includes('?') ? '&' : '?'}mode=training`;
  await page.goto(url);
  await page.waitForFunction(() => document.documentElement.dataset.ready === 'true', null, {
    timeout: 30_000,
  });
  await page.waitForFunction(() => window.__runeblade !== undefined);
}

export async function state(page: Page): Promise<TestState> {
  return page.evaluate(() => {
    if (!window.__runeblade) throw new Error('test hooks missing');
    return window.__runeblade.state();
  });
}

/** Freezes real time; the game then moves only through advance(). */
export async function pause(page: Page): Promise<void> {
  await page.evaluate(() => window.__runeblade?.pause());
}

/** Advances a paused game by exact 60 Hz frames. */
export async function advance(page: Page, ms: number): Promise<void> {
  await page.evaluate((duration) => window.__runeblade?.advance(duration), ms);
}

/** Advances a paused game by `ms` of simulation, drawing only the last frame. */
export async function fastForward(page: Page, ms: number): Promise<void> {
  await page.evaluate((duration) => window.__runeblade?.fastForward(duration), ms);
}

export async function fighter(page: Page): Promise<NonNullable<TestState['fighter']>> {
  const s = await state(page);
  expect(s.fighter).not.toBeNull();
  return s.fighter as NonNullable<TestState['fighter']>;
}
