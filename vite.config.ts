import { execSync } from 'node:child_process';
import { readFileSync } from 'node:fs';
import { defineConfig, loadEnv, type Plugin } from 'vite';
import { emblemSvg, svgDataUrl } from './tools/icons.ts';

interface PackageJson {
  version: string;
}

const pkg = JSON.parse(
  readFileSync(new URL('./package.json', import.meta.url), 'utf8'),
) as PackageJson;

function gitShortSha(): string {
  try {
    return execSync('git rev-parse --short HEAD', { stdio: ['ignore', 'pipe', 'ignore'] })
      .toString()
      .trim();
  } catch {
    return 'nogit';
  }
}

/** Injects the favicon generated from the rune sigil code (SPEC §7.6). */
function runeIcons(): Plugin {
  return {
    name: 'runeblade-icons',
    transformIndexHtml() {
      return [
        {
          tag: 'link',
          attrs: { rel: 'icon', type: 'image/svg+xml', href: svgDataUrl(emblemSvg()) },
          injectTo: 'head',
        },
      ];
    },
  };
}

/**
 * Build modes:
 * - production (npm run build): the shipped game. Debug tools are stripped.
 * - debug (npm run build:debug): keeps the debug overlay and test hooks; used by e2e tests.
 * - preview: debug plus CSP-safe rendering, for test builds shared on sandboxed hosts.
 */
const OUT_DIRS: Record<string, string> = {
  production: 'dist',
  debug: 'dist-debug',
  preview: 'dist-preview',
};

export default defineConfig(({ mode, command }) => {
  const env = loadEnv(mode, process.cwd(), 'VITE_');
  const debug = command === 'serve' || env.VITE_DEBUG === '1';
  return {
    // Relative URLs so the same build runs from a sub-path (GitHub Pages) and from the root.
    base: './',
    plugins: [runeIcons()],
    define: {
      __APP_VERSION__: JSON.stringify(pkg.version),
      __BUILD_SHA__: JSON.stringify(gitShortSha()),
      __DEBUG__: JSON.stringify(debug),
      __CSP_SAFE__: JSON.stringify(env.VITE_CSP_SAFE === '1'),
    },
    server: { host: true, port: 5173 },
    preview: { host: true, port: 4173 },
    build: {
      target: 'es2022',
      outDir: OUT_DIRS[mode] ?? 'dist',
      emptyOutDir: true,
      sourcemap: false,
      assetsInlineLimit: 0,
      chunkSizeWarningLimit: 1200,
    },
  };
});
