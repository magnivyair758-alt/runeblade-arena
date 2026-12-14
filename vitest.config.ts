import { defineConfig } from 'vitest/config';

export default defineConfig({
  define: {
    __APP_VERSION__: JSON.stringify('test'),
    __BUILD_SHA__: JSON.stringify('test'),
    __DEBUG__: JSON.stringify(false),
    __CSP_SAFE__: JSON.stringify(false),
  },
  test: {
    include: ['tests/**/*.test.ts'],
    environment: 'node',
    reporters: process.env.CI ? ['default', 'github-actions'] : ['default'],
  },
});
