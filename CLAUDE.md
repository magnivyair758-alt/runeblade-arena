# Runeblade Arena: working notes for Claude Code

The full specification is SPEC.md. Plan: docs/PLAN.md. Status: docs/PROGRESS.md (read it first
when resuming). Decisions: docs/DECISIONS.md. Architecture: docs/ARCHITECTURE.md.

## Commands

| Command               | Does                                                                                  |
| --------------------- | ------------------------------------------------------------------------------------- |
| `npm run dev`         | Vite dev server on the LAN (phone testing at http://<pc-ip>:5173)                     |
| `npm run check`       | typecheck + lint + format check + unit tests + license check: run before every commit |
| `npm run test`        | Vitest unit, simulation and determinism tests                                         |
| `npm run test:e2e`    | Playwright on desktop and mobile emulation (builds the debug bundle)                  |
| `npm run shots`       | screenshots of key screens into shots/ for visual review                              |
| `npm run build`       | production build into dist/ (debug code stripped)                                     |
| `npm run build:debug` | build with debug overlay and test hooks into dist-debug/                              |
| `npm run licenses`    | regenerate THIRD_PARTY_LICENSES.md after changing dependencies                        |

No Playwright browser download? Use an installed Chrome: `PW_CHANNEL=chrome npm run test:e2e`.

## Invariants (SPEC §14.2), enforced by ESLint where possible

1. `src/sim` and `src/content` are pure: no DOM, PixiJS, Web Audio, timers, `Date`, `performance`,
   `Math.random` or engine trig (`Math.sin`, `cos`, `atan2`, `pow`, ...). Use `core/rng` and
   `core/dmath`. They run in Node for tests.
2. Fixed 60 Hz step with an accumulator (`core/loop`); render interpolates between the last two
   states; at most 5 catch-up ticks after a stall.
3. Presentation never mutates simulation state. The sim emits events; render, audio, haptics
   subscribe.
4. Every tunable number lives in `src/content` (gameplay) or `src/config` (engine, quality),
   with TypeScript types. No magic numbers in systems.
5. No allocations per frame in hot paths: pools (`core/pool`), typed arrays, reused objects.
   No `splice`, spread, closures or `new` inside per-frame loops.
6. Broad phase: spatial hash grid with 128-unit cells; narrow phase: circles, arcs, capsules, rays.
7. Entity storage: struct of arrays per archetype (`sim/actors.ts`).
8. Network and save data: binary codecs over DataView, each with a version byte.
9. Survive WebGL context loss: bake art into canvas-backed textures (re-uploaded automatically);
   re-bake anything rendered into RenderTextures.
10. Strict TypeScript, no `any` outside boundary adapters, modules under 400 lines (lint error),
    JSDoc on public APIs.
11. Dev-only code lives in `src/debug` and loads only behind `__DEBUG__`; production builds
    strip it (verify with a grep of dist/).

## Conventions

- Simulation angles are uint16 "angle units" (65536 = full turn, 0 = +x, 16384 = +y = down).
- World units: 1 unit = 1 px at the 1920x1080 reference view; y grows downward.
- Player-facing text only through `t()` from `src/ui/i18n.ts`; add every key to both
  `locales/en.json` and `locales/he.json` (a test checks parity and real translation).
  Debug tools are English-only and exempt.
- Hebrew: `dir="rtl"` on the root; menus mirror; key names and numbers stay LTR (`dir="ltr"`
  wrappers); the game world and HUD never mirror.
- Colours: element colours (config/colors.ts) only for spells; danger red only for enemy threats.
- Names, art and audio are original. Never copy from existing games; never use 5- or 6-point
  stars or other real-world symbols in rune art.
- Keys bind by `KeyboardEvent.code` (physical position), so any keyboard layout works.
- Imports: extensionless in src; the Vite config chain (`tools/`, `bake/runes.ts`) uses `.ts`.
- Files: kebab or camel case as existing; one concept per module.

## Workflow

- Work phase by phase (SPEC §17). Each phase ends with `npm run check`, e2e green, screenshots
  reviewed, a commit and a report of under 15 lines; then wait for "next".
- Before adding a dependency: `npm view <pkg> version`, check license, size and maintenance,
  install with `--save-exact`, then `npm run licenses`.
- Read installed type definitions or `node_modules/pixi.js/skills/` before using a library API.
  PixiJS v8 only (`new Graphics().rect().fill()`, never `beginFill`).
- After visual changes: `npm run shots`, open the images, judge them like an art director.
- Keep docs/PROGRESS.md current (done, in progress, next, known issues) before long sessions end.
- Never commit secrets: `.env.local` is git-ignored; `.env.example` documents variables.

## Android

`android/` is the Capacitor 8 project; edit native files by hand only for app shape (manifest,
MainActivity, themes). `npx cap sync android` copies dist/ in and regenerates the git-ignored
`capacitor-cordova-android-plugins`. CI workflow `android.yml` builds and publishes test APKs.

## Build modes

`__DEBUG__` is true in `vite` dev, `--mode debug` and `--mode preview`. `--mode preview` also sets
`__CSP_SAFE__` (PixiJS without eval) for sandboxed hosts. Production (`npm run build`) has neither.
Test hooks: `window.__runeblade` (state, pause, advance, setInput, loseContext) in debug builds.
