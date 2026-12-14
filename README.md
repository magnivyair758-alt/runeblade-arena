# Runeblade Arena

A free 2D top-down arena brawler of blades and sorcery for phones and computers. Every fighter
carries one weapon and three spells and wins by chaining elemental reactions. All art and sound is
generated in code. No ads, no purchases, no accounts.

Status: Phase 0 of 10 (foundations). See docs/PROGRESS.md.

## Requirements

- Node.js 22.12 or newer, and Git.
- Later phases: Android Studio Otter (2025.2.1) or newer for Android, a Mac with Xcode 26 for iOS,
  the Rust toolchain for desktop builds.

## Quick start

```bash
npm ci
npm run dev
```

Open the "Local" URL on this computer. To test on a phone, connect it to the same Wi-Fi and open
the "Network" URL that Vite prints (for example http://192.168.1.20:5173).

## Controls (Phase 0)

| Device             | Move                           | Aim              |
| ------------------ | ------------------------------ | ---------------- |
| Keyboard and mouse | W A S D or arrow keys          | mouse            |
| Gamepad            | left stick                     | right stick      |
| Touch (landscape)  | drag anywhere on the left half | follows movement |

F3 (or a tap on it) toggles the debug overlay in development builds. The language button switches
between English and Hebrew instantly.

## Scripts

| Script             | Does                                                     |
| ------------------ | -------------------------------------------------------- |
| `npm run dev`      | dev server, also on the LAN                              |
| `npm run check`    | typecheck, lint, format check, unit tests, license check |
| `npm run test`     | unit, simulation and determinism tests                   |
| `npm run test:e2e` | Playwright tests on desktop and mobile emulation         |
| `npm run shots`    | screenshots of key screens into shots/                   |
| `npm run build`    | production web build into dist/                          |
| `npm run preview`  | serve dist/ locally                                      |
| `npm run licenses` | regenerate THIRD_PARTY_LICENSES.md                       |

Playwright needs a browser: `npx playwright install chromium`, or use an installed Chrome with
`PW_CHANNEL=chrome npm run test:e2e`.

## Android APK

Built with Capacitor 8. Requirements: JDK 21 and the Android SDK (both come with Android Studio
Otter 2025.2.1 or newer; set `ANDROID_HOME` if Gradle cannot find the SDK).

```bash
npm run build:android        # dist-android/RunebladeArena-<version>.apk
npm run build:android:test   # same, with the FPS and timing overlay for device testing
```

Without Android Studio: push to GitHub and the `Android APK` workflow builds the test APK on every
push to `main` and publishes it under Releases. To install on a phone, download the `.apk`, let the
browser install unknown apps when Android asks, and open the file. Every build is signed with the
same debug key (`android/app/debug.keystore`), so new builds install over old ones.

`npm run android:assets` re-renders the launcher icons and splash screens from the rune emblem.

## Deploying to GitHub Pages (free)

1. Push this folder to a public GitHub repository, branch `main`.
2. In the repository: Settings > Pages > Build and deployment > Source: **GitHub Actions**.
3. Every push to `main` runs `.github/workflows/ci.yml`: checks, end-to-end tests, build, deploy.
   The site appears at `https://<user>.github.io/<repo>/`.

The build uses relative URLs, so the same `dist/` also works from the root of any host.

## Project layout

```
src/
  config/    game config, constants, quality tiers, colour language
  core/      fixed-step loop, seeded RNG, deterministic math, pools, events, InputFrame
  content/   data only: tuning, arenas (weapons, spells, enemies... later)
  sim/       pure deterministic simulation
  input/     keyboard, mouse, gamepad, touch to InputFrame
  render/    PixiJS layers, camera, baked procedural art, views
  ui/        DOM shell, i18n (en, he), styles
  platform/  storage, device, fullscreen, touch defenses
  debug/     overlay and test hooks (development builds only)
tests/       Vitest
e2e/         Playwright
tools/       build-time tools (icons from rune code)
android/     Capacitor Android project (Java activity, resources, Gradle)
scripts/     screenshots, license check
docs/        PLAN, ARCHITECTURE, DECISIONS, PROGRESS
```

## Licenses

The game's own code and generated assets belong to this project. Third-party packages and their
licenses: THIRD_PARTY_LICENSES.md (permissive only; GPL-family licenses are rejected by
`npm run check`).
