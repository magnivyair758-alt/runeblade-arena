#!/usr/bin/env node
/**
 * Screenshot script for visual review (SPEC §16.2): builds the debug bundle, serves it, freezes
 * time through the test hooks and captures key screens at desktop and phone sizes into shots/.
 *
 * Usage: npm run shots [-- --skip-build] [--only=core|arena]
 * Set PW_CHANNEL=chrome to use an installed Google Chrome instead of Playwright's Chromium.
 */

import { spawn, spawnSync } from 'node:child_process';
import { mkdirSync } from 'node:fs';
import { chromium, devices } from '@playwright/test';

const PORT = 4174;
const URL = `http://localhost:${PORT}/`;
const OUT = 'shots';
const skipBuild = process.argv.includes('--skip-build');
/** `--only=arena` captures just the Gauntlet, boss, menu and Battleground screens. */
const only = process.argv.find((a) => a.startsWith('--only='))?.slice(7) ?? '';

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
    // Own process group, so stopping it also stops vite behind the shell.
    detached: process.platform !== 'win32',
  },
);

function stopServer() {
  try {
    if (process.platform === 'win32') server.kill();
    else process.kill(-server.pid, 'SIGTERM');
  } catch {
    // Already gone.
  }
}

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
  await page.goto(
    URL + query + (query.includes('mode=') ? '' : `${query ? '&' : '?'}mode=training`),
  );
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
  if (only !== 'arena') {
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

    // Combat at 1080p: the combo against the training dummy, frame by frame.
    {
      const ctx = await browser.newContext({ viewport: { width: 1920, height: 1080 } });
      const page = await open(ctx, '?lang=en');
      const tick = 1000 / 60;
      await setInput(page, { moveX: 127, aim: 0 });
      await advance(page, 900);
      const strike = async () => {
        await setInput(page, { aim: 0, buttons: 1 });
        await advance(page, tick);
        await setInput(page, { aim: 0 });
      };
      await strike();
      await advance(page, 3 * tick);
      await shot(page, 'combat-1-windup');
      await advance(page, 3 * tick);
      await shot(page, 'combat-2-contact');
      await advance(page, 12 * tick);
      await shot(page, 'combat-3-recoil');
      await advance(page, 6 * tick);
      await strike();
      await advance(page, 22 * tick);
      await strike();
      await advance(page, 11 * tick);
      await shot(page, 'combat-4-finisher-impact');
      await advance(page, 10 * tick);
      await shot(page, 'combat-5-finisher-after');
      await setInput(page, { moveY: 127, aim: 16384, buttons: 4 });
      await advance(page, 5 * tick);
      await shot(page, 'combat-6-dash');
      await setInput(page, null);
      await ctx.close();
    }

    // Spells and reactions at 1080p (Phase 2). Each scene: loadout, place, cast, capture.
    {
      const tick = 1000 / 60;
      const press = async (page, button, aim) => {
        await setInput(page, { aim, buttons: button });
        await advance(page, tick);
        await setInput(page, { aim });
      };
      const scene = async (lang, loadout, x, y) => {
        const ctx = await browser.newContext({ viewport: { width: 1920, height: 1080 } });
        const page = await open(ctx, `?lang=${lang}`);
        await page.evaluate(
          ([l, px, py]) => {
            window.__runeblade.setLoadout(l);
            window.__runeblade.place(px, py);
          },
          [loadout, x, y],
        );
        await advance(page, 400);
        return { ctx, page };
      };
      const angleTo = (dx, dy) => Math.round((Math.atan2(dy, dx) / (Math.PI * 2)) * 65536) & 0xffff;
      const SPELL1 = 8;
      const SPELL2 = 16;
      const SPELL3 = 32;
      const ULT = 64;

      {
        const { ctx, page } = await scene('en', 1, 1100, 470);
        await press(page, SPELL1, 32768);
        await advance(page, 300);
        await shot(page, 'spell-1-fireball');
        await advance(page, 380);
        await shot(page, 'spell-2-ignition');
        await advance(page, 450);
        await shot(page, 'spell-3-ignition-after');
        await ctx.close();
      }
      {
        const { ctx, page } = await scene('en', 2, 1200, 720);
        await press(page, SPELL2, 0);
        await advance(page, 420);
        await shot(page, 'spell-4-tidal-wave');
        await advance(page, 430);
        await press(page, SPELL1, 0);
        await advance(page, 8 * tick);
        await shot(page, 'spell-5-conduction');
        await ctx.close();
      }
      {
        const { ctx, page } = await scene('he', 0, 1440, 720);
        await press(page, SPELL3, 0);
        await advance(page, 9 * tick);
        await press(page, SPELL1, 0);
        await advance(page, 14 * tick);
        await shot(page, 'spell-6-frozen-he');
        for (let k = 0; k < 3; k++) {
          await press(page, 1, 0);
          await advance(page, (k < 2 ? 21 : 10) * tick);
        }
        await advance(page, 2 * tick);
        await shot(page, 'spell-7-shatter-he');
        await ctx.close();
      }
      {
        const { ctx, page } = await scene('en', 1, 1400, 720);
        await press(page, SPELL2, 0);
        await advance(page, 14 * tick);
        await press(page, SPELL1, 0);
        await advance(page, 900);
        await shot(page, 'spell-8-steam');
        await ctx.close();
      }
      {
        const { ctx, page } = await scene('en', 1, 1000, 820);
        await press(page, SPELL1, angleTo(-300, 225));
        await advance(page, 1300);
        await shot(page, 'spell-9-wildfire');
        await ctx.close();
      }
      {
        const { ctx, page } = await scene('en', 0, 1300, 720);
        await advance(page, 4200);
        await press(page, ULT, 0);
        await advance(page, 300);
        await setInput(page, { moveX: 127, aim: 0 });
        await advance(page, 450);
        await shot(page, 'spell-10-tempest');
        await setInput(page, null);
        await ctx.close();
      }
    }

    // Phone: aiming a spell by touch shows the ground indicator and the cancel zone.
    {
      const ctx = await browser.newContext({ ...devices['Galaxy A55 landscape'] });
      const page = await open(ctx, '?lang=en');
      await page.evaluate(() => window.__runeblade.setLoadout(2));
      await advance(page, 400);
      const { width, height } = page.viewportSize();
      const cdp = await ctx.newCDPSession(page);
      const ax = width - 24 - 44;
      const ay = height - 22 - 44;
      const sx = ax + Math.cos((240 * Math.PI) / 180) * 100;
      const sy = ay + Math.sin((240 * Math.PI) / 180) * 100;
      await cdp.send('Input.dispatchTouchEvent', {
        type: 'touchStart',
        touchPoints: [{ x: sx, y: sy, id: 4 }],
      });
      await cdp.send('Input.dispatchTouchEvent', {
        type: 'touchMove',
        touchPoints: [{ x: sx + 70, y: sy - 20, id: 4 }],
      });
      await advance(page, 200);
      await shot(page, 'phone-spell-aim');
      await cdp.send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] });
      await advance(page, 700);
      await shot(page, 'phone-spell-cast');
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
      // Thumb on the joystick, other thumb on Attack.
      const button = await page.evaluate(() => {
        const r = document.querySelector('canvas').getBoundingClientRect();
        return { w: r.width, h: r.height };
      });
      const attack = { x: button.w - 24 - 44, y: button.h - 22 - 44, id: 2 };
      await cdp.send('Input.dispatchTouchEvent', {
        type: 'touchStart',
        touchPoints: [{ ...thumb, x: thumb.x + 48, y: thumb.y - 30 }, attack],
      });
      await advance(page, 7 * (1000 / 60));
      await shot(page, 'phone-landscape-attack');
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
  }

  if (only !== 'core') {
    const tick = 1000 / 60;
    // The menu, in English and Hebrew.
    for (const lang of ['en', 'he']) {
      const ctx = await browser.newContext({ viewport: { width: 1920, height: 1080 } });
      const page = await open(ctx, `?lang=${lang}&mode=menu`);
      await advance(page, 600);
      await page.waitForTimeout(400);
      await shot(page, `menu-${lang}`);
      await page.click('[data-testid="settings-button"]');
      await page.waitForTimeout(200);
      await shot(page, `settings-${lang}`);
      await ctx.close();
    }
    // Gauntlet: the room card, the first waves, boons, then the boss.
    {
      const ctx = await browser.newContext({ viewport: { width: 1920, height: 1080 } });
      const page = await open(ctx, '?lang=en&mode=gauntlet');
      const heal = () => page.evaluate(() => window.__runeblade.heal());
      await advance(page, 700);
      await shot(page, 'gauntlet-1-room-card');
      await advance(page, 2600);
      await shot(page, 'gauntlet-2-spawns');
      await setInput(page, { moveX: 60, moveY: -30, aim: 60000 });
      await advance(page, 3200);
      await heal();
      await shot(page, 'gauntlet-3-wave');
      await setInput(page, { aim: 60000, buttons: 1 });
      await advance(page, 1500);
      await heal();
      await shot(page, 'gauntlet-4-melee');
      await setInput(page, null);
      for (let room = 0; room < 3; room++) {
        await page.evaluate(() => window.__runeblade.skipRoom());
        await advance(page, room === 0 ? 2200 : 4200);
        if (room === 0) {
          await page.waitForTimeout(300);
          await shot(page, 'gauntlet-5-boon-card');
        }
        await advance(page, 1600);
      }
      await advance(page, 1500);
      await page.waitForTimeout(200);
      await shot(page, 'gauntlet-6-boss-intro');
      await advance(page, 2200);
      await heal();
      await shot(page, 'gauntlet-7-boss');
      await advance(page, 2600);
      await heal();
      await shot(page, 'gauntlet-8-boss-attacks');
      await page.evaluate(() => window.__runeblade.skipRoom());
      await advance(page, 600);
      await page.waitForTimeout(300);
      await shot(page, 'gauntlet-9-victory');
      await ctx.close();
    }
    // Battleground: round card, then a four-way brawl.
    for (const [lang, name] of [
      ['en', 'battleground'],
      ['he', 'battleground-he'],
    ]) {
      const ctx = await browser.newContext({ viewport: { width: 1920, height: 1080 } });
      const page = await open(ctx, `?lang=${lang}&mode=battleground`);
      await advance(page, 500);
      await page.waitForTimeout(200);
      await shot(page, `${name}-1-round`);
      await advance(page, 2400);
      await setInput(page, { moveX: -60, moveY: -20, aim: 32768 });
      await advance(page, 2400);
      await shot(page, `${name}-2-brawl`);
      await setInput(page, { aim: 32768, buttons: 1 });
      await advance(page, 40 * tick);
      await shot(page, `${name}-3-clash`);
      await setInput(page, null);
      await ctx.close();
    }
    // Phone: Gauntlet fight with touch controls.
    {
      const ctx = await browser.newContext({ ...devices['Galaxy A55 landscape'] });
      const page = await open(ctx, '?lang=en&mode=gauntlet');
      await advance(page, 6500);
      await page.evaluate(() => window.__runeblade.heal());
      await shot(page, 'phone-gauntlet');
      await ctx.close();
    }
  }
} finally {
  await browser.close();
  stopServer();
}
