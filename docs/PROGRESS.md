# Progress

Last updated: 14 December 2026, end of Phase 0.

## Done

Phase 0: Foundations

- Tooling: Vite 8.4.3, TypeScript 6.0.3 strict, ESLint 10 type-checked with sim purity rules,
  Prettier, Vitest 5, Playwright 1.66; `npm run check`; git from the first commit.
- Docs: SPEC.md, CLAUDE.md, PLAN, ARCHITECTURE, DECISIONS, PROGRESS, README,
  THIRD_PARTY_LICENSES (generated and checked).
- core: fixed-step 60 Hz loop (catch-up cap 5, frame cap by due time), sfc32 RNG, deterministic
  trig, pools, typed event bus, InputFrame with 6-byte codec, frame stats.
- sim: struct-of-arrays actor store, fighter movement (Appendix A numbers), world hash.
- input: keyboard by physical key, mouse aim, standard gamepad, floating multi-touch joystick,
  last-used device switching for hints.
- render: PixiJS v8 WebGL, layer stack per SPEC §7.5, fixed 1920x1080 view with decorative
  border, critically damped camera with 12% look-ahead, interpolation, baked procedural floor with
  rune sigil and rim-lit walls, glowing placeholder fighter (orb, blade, ring, light, trail),
  ambient motes, vignette, touch joystick HUD, portrait rotate screen.
- ui: English and Hebrew with instant RTL switching (saved), control hints, fullscreen and language
  buttons, loading and fatal-error messages.
- debug: overlay (F3 or tap) and test hooks; stripped from production builds.
- tests: 56 unit tests incl. 3,600-tick determinism; 15 e2e tests on desktop and mobile emulation.
- CI: GitHub Actions workflow for check, e2e, build and GitHub Pages deploy.
- Favicon generated at build time from the rune sigil code.

Android packaging (pulled forward from Phase 10 at the owner's request)

- Capacitor 8.7.1 Android project: landscape, full screen with hidden system bars, screen kept on,
  dark launch theme, Hebrew app name, icons and splash screens rendered from the rune emblem,
  shared debug signing key, version code from package.json plus the CI run number.
- `npm run build:android` / `build:android:test` (with the FPS overlay) and a GitHub Actions
  workflow that builds the test APK and publishes it as a pre-release.
- Checked here: MainActivity compiles against the AndroidX API shapes, build.gradle parses, Capacitor
  sync works. Not yet built: the Android SDK is not reachable from this workspace (see D-021).

- Repository: github.com/magnivyair758-alt/runeblade-arena. First CI run: checks, e2e and build
  green; the Android workflow built and published RunebladeArena-0.1.0-test.apk (pre-release
  android-build-1). The Pages deploy waits for Pages to be enabled (Settings > Pages > GitHub Actions).

## In progress

Nothing. Waiting for "next" to start Phase 1.

## Next: Phase 1, one perfect hit

Runeblade 3-hit combo (attack data: startup, active, recovery frames; 110-degree arcs; 14/14/24),
dash with i-frames, input buffer 120 ms and cancels, training dummy with hurtbox, spatial hash and
arc/circle narrow phase, sim events (hit, dash), hit-stop (50/90 ms), trauma screen shake, hit flash,
sparks with a pooled particle system, weapon swing trail, damage numbers, Web Audio engine with
buses and 6 layered sounds (swing, hit cloth, hit armor, dash, footstep, UI click), touch Attack
and Dash buttons. Done when hitting the dummy feels punchy within 10 seconds and screenshots pass.

## Known issues and notes

- Not yet tested on a real phone, desktop GPU or physical gamepad by a person: Phase 0 report asks
  for that check.
- GitHub repository and Pages are not set up yet (needs the owner's GitHub account).
- Headless CI renders WebGL in software, so frame rates there say nothing about real devices;
  `npm run bench` (Phase 4) will measure CPU budgets and real-device runs cover the GPU.
- The decorative border is plain; it gets carved ornament in the Phase 4 art pass.
- Floor tiles are regular; Phase 4 adds per-biome materials, decals and the light map.
- PWA, offline and install flow arrive in Phase 8; audio in Phase 1.
- Without WebGL, PixiJS falls back to its Canvas 2D renderer: Phase 0 runs fine there (checked
  in a WebGL-less viewer: about 56 fps, no errors), but meshes and filters from Phase 1 on will not
  draw. Phase 4: detect the canvas renderer, force the Low tier and tell the player.
- Android: back button closes the app until the pause menu exists (Phase 5); haptics plugin in
  Phase 8; store signing and Play listing in Phase 10.
- A private preview page of this build exists (CSP-safe preview mode); GitHub Pages replaces it
  once a repository is set up.
