import { defineConfig, devices } from '@playwright/test';

/**
 * End-to-end tests run against the debug build (dev tools and test hooks kept, see docs/ARCHITECTURE.md).
 * PW_CHANNEL=chrome uses an installed Google Chrome instead of Playwright's own Chromium download.
 */
const channel = process.env.PW_CHANNEL;
const port = 4173;

// Headless Chromium has no GPU: allow the SwiftShader software WebGL fallback explicitly.
const launchOptions = {
  args: ['--enable-unsafe-swiftshader', '--use-angle=swiftshader', '--ignore-gpu-blocklist'],
};

export default defineConfig({
  testDir: 'e2e',
  fullyParallel: true,
  forbidOnly: Boolean(process.env.CI),
  retries: process.env.CI ? 1 : 0,
  workers: process.env.CI ? 2 : 2,
  reporter: process.env.CI ? [['github'], ['list']] : 'list',
  timeout: 45_000,
  use: {
    baseURL: `http://localhost:${port}`,
    trace: 'retain-on-failure',
    ...(channel ? { channel } : {}),
    launchOptions,
  },
  webServer: {
    command: `npm run build:debug && npx vite preview --outDir dist-debug --port ${port} --strictPort`,
    url: `http://localhost:${port}`,
    reuseExistingServer: !process.env.CI,
    timeout: 180_000,
  },
  projects: [
    {
      name: 'desktop',
      use: { ...devices['Desktop Chrome'], viewport: { width: 1280, height: 720 }, launchOptions },
    },
    {
      name: 'mobile',
      use: { ...devices['Galaxy A55 landscape'], launchOptions },
    },
  ],
});
