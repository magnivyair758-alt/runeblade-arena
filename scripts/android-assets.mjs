#!/usr/bin/env node
/**
 * Renders the Android launcher icons and splash screens from the rune emblem (tools/icons.ts)
 * into android/app/src/main/res. Run after changing the emblem: npm run android:assets
 * Uses Playwright's browser to rasterize the SVGs (PW_CHANNEL=chrome for an installed Chrome).
 */

import { mkdirSync } from 'node:fs';
import { dirname } from 'node:path';
import { chromium } from '@playwright/test';
import { adaptiveForegroundSvg, emblemSvg, roundEmblemSvg, splashSvg } from '../tools/icons.ts';

const RES = 'android/app/src/main/res';
const DENSITIES = { mdpi: 1, hdpi: 1.5, xhdpi: 2, xxhdpi: 3, xxxhdpi: 4 };
/** Landscape splash sizes per density, as in the Capacitor template. */
const SPLASH = {
  mdpi: [480, 320],
  hdpi: [800, 480],
  xhdpi: [1280, 720],
  xxhdpi: [1600, 960],
  xxxhdpi: [1920, 1280],
};

const jobs = [];
for (const [density, scale] of Object.entries(DENSITIES)) {
  const icon = Math.round(48 * scale);
  const foreground = Math.round(108 * scale);
  jobs.push(
    {
      path: `${RES}/mipmap-${density}/ic_launcher.png`,
      w: icon,
      h: icon,
      svg: emblemSvg(64, icon),
    },
    {
      path: `${RES}/mipmap-${density}/ic_launcher_round.png`,
      w: icon,
      h: icon,
      svg: roundEmblemSvg(64, icon),
    },
    {
      path: `${RES}/mipmap-${density}/ic_launcher_foreground.png`,
      w: foreground,
      h: foreground,
      svg: adaptiveForegroundSvg(foreground),
    },
  );
  const [lw, lh] = SPLASH[density];
  jobs.push(
    { path: `${RES}/drawable-land-${density}/splash.png`, w: lw, h: lh, svg: splashSvg(lw, lh) },
    { path: `${RES}/drawable-port-${density}/splash.png`, w: lh, h: lw, svg: splashSvg(lh, lw) },
  );
}
jobs.push({ path: `${RES}/drawable/splash.png`, w: 480, h: 320, svg: splashSvg(480, 320) });

const browser = await chromium.launch({ channel: process.env.PW_CHANNEL || undefined });
try {
  const page = await browser.newPage();
  for (const job of jobs) {
    await page.setViewportSize({ width: job.w, height: job.h });
    await page.setContent(
      `<!doctype html><html><body style="margin:0;background:transparent">${job.svg}</body></html>`,
    );
    mkdirSync(dirname(job.path), { recursive: true });
    await page.screenshot({
      path: job.path,
      omitBackground: true,
      clip: { x: 0, y: 0, width: job.w, height: job.h },
    });
  }
  console.log(`Rendered ${jobs.length} Android icons and splash screens into ${RES}.`);
} finally {
  await browser.close();
}
