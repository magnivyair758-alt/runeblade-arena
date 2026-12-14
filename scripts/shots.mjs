#!/usr/bin/env node
/**
 * Screenshot script for visual review (SPEC §16.2): builds the debug bundle, serves it, freezes
 * time through the test hooks and captures key screens at desktop and phone sizes into shots/.
 *
 * Usage: npm run shots [-- --skip-build]
 * Set PW_CHANNEL=chrome to use an installed Google Chrome instead of Playwright's Chromium.
 */

import { spawn, spawnSync } from 'node:child_process';
import { mkdirSync } from 'node:fs';
import { chromium, devices } from '@playwright/test';

const PORT = 4174;
const URL = `http://localhost:${PORT}/`;
const OUT = 'shots';
const skipBuild = process.argv.includes('--skip-build');

if (!skipBuild) {
  const build = spawnSync('npm', ['run', 'build:debug'], { stdio: 'inherit', shell: true });
  if (build.status !== 0) process.exit(build.status ?? 1);
}
mkdirSync(OUT, { recursive: true });

const server = spawn(
  'npx',
  ['vite', 'preview', '--outDir', 'dist-debug', '--port', String(PORT), '--strictPort'],
  {
    stdio: 'ignore',
    shell: true,
  },
);

async function waitForServer() {
  for (let i = 0; i < 100; i++) {
    try {
      const res = await fetch(URL);
      if (res.ok) return;
    } catch {
      // not up yet
    }
    await new Promise((r) => setTimeout(r, 150));
  }
  throw new Error('preview server did not start');
}

const browser = await chromium.launch({
  channel: process.env.PW_CHANNEL || undefined,
  args: ['--enable-unsafe-swiftshader', '--use-angle=swiftshader', '--ignore-gpu-blocklist'],
});

/** Opens the game frozen in time with the debug overlay hidden. */
async function open(context, query = '') {
  const page = await context.newPage();
  await page.goto(URL + query);
  await page.waitForFunction(() => document.documentElement.dataset.ready === 'true');
  await page.evaluate(() => {
    window.__runeblade.pause();
    const overlay = document.querySelector('[data-testid="debug-overlay"]');
    if (overlay) overlay.style.display = 'none';
  });
  return page;
}

const advance = (page, ms) => page.evaluate((d) => window.__runeblade.advance(d), ms);
const setInput = (page, f) => page.evaluate((frame) => window.__runeblade.setInput(frame), f);

async function shot(page, name) {
  await page.screenshot({ path: `${OUT}/${name}.png` });
  console.log(`  ${OUT}/${name}.png`);
}

try {
  await waitForServer();
  console.log('Capturing screenshots:');

  // Desktop 1080p: idle, then moving with the trail.
  {
    const ctx = await browser.newContext({ viewport: { width: 1920, height: 1080 } });
    const page = await open(ctx, '?lang=en');
    await advance(page, 1200);
    await shot(page, 'desktop-1080p-idle');
    await setInput(page, { moveX: 127, moveY: -45, aim: 61000 });
    await advance(page, 700);
    await shot(page, 'desktop-1080p-moving');
    await setInput(page, { moveX: -127, moveY: 127, aim: 24000 });
    await advance(page, 2600);
    await shot(page, 'desktop-1080p-corner');
    await ctx.close();
  }

  // Ultra-wide: the extra width must become border, not arena.
  {
    const ctx = await browser.newContext({ viewport: { width: 2560, height: 1080 } });
    const page = await open(ctx, '?lang=en');
    await advance(page, 800);
    await shot(page, 'desktop-ultrawide');
    await ctx.close();
  }

  // Mid-range phone in landscape, thumb on the joystick.
  {
    const ctx = await browser.newContext({ ...devices['Galaxy A55 landscape'] });
    const page = await open(ctx, '?lang=en');
    const { width, height } = page.viewportSize();
    const cdp = await ctx.newCDPSession(page);
    const thumb = { x: width * 0.18, y: height * 0.66, id: 1 };
    await advance(page, 300);
    await shot(page, 'phone-landscape-idle');
    await cdp.send('Input.dispatchTouchEvent', { type: 'touchStart', touchPoints: [thumb] });
    await cdp.send('Input.dispatchTouchEvent', {
      type: 'touchMove',
      touchPoints: [{ ...thumb, x: thumb.x + 48, y: thumb.y - 30 }],
    });
    await advance(page, 600);
    await shot(page, 'phone-landscape-joystick');
    await cdp.send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] });
    await ctx.close();
  }

  // Phone held upright: the rotate screen, in English and Hebrew.
  for (const lang of ['en', 'he']) {
    const ctx = await browser.newContext({ ...devices['Galaxy A55'] });
    const page = await open(ctx, `?lang=${lang}`);
    await page.waitForTimeout(900);
    await shot(page, `phone-portrait-rotate-${lang}`);
    await ctx.close();
  }

  // Tablet 4:3 with Hebrew interface.
  {
    const ctx = await browser.newContext({
      viewport: { width: 1180, height: 820 },
      deviceScaleFactor: 2,
      hasTouch: true,
      isMobile: true,
    });
    const page = await open(ctx, '?lang=he');
    await advance(page, 800);
    await shot(page, 'tablet-hebrew');
    await ctx.close();
  }
} finally {
  await browser.close();
  server.kill();
}
