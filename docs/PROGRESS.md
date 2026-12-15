# Progress

Last updated: 15 December 2026, Phase 3 with Battleground.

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

Phase 1: One perfect hit

- sim: Runeblade 3-hit combo from frame data, dash with invulnerability and cooldown, 120 ms input
  buffer, cancels, training dummies (poise, stagger, reform, drift home), spatial hash broad phase
  and arc/circle narrow phase, global or local hit-stop, preallocated sim event queue. 15 combat
  tests; determinism test now includes attacks and dashes.
- render: swing animation with anticipation and follow-through, slash crescents, pooled additive
  particles (sparks, glints, chips, dust), impact rings, trauma screen shake with roll and zoom
  punch, dummy wobble and hit flash, damage numbers, dash streak and footstep dust.
- audio: synthesized sound engine (D-023) with swing, heavy swing, hit, heavy hit, dash,
  footstep, UI click and break sounds; stereo position from screen x; pitch rises per combo step.
- haptics: 15 ms vibration on a heavy hit, shatter pattern on a break, gamepad dual-rumble;
  VIBRATE permission in the Android manifest.
- input: touch Attack and Dash buttons with smart aim and drag aim, gamepad aim-assist cone,
  safe-area layout; hints for Attack and Dash in English and Hebrew.
- tests: 78 unit tests; e2e adds combo-hits-dummy, dash and sound-loading checks. Screenshots of
  wind-up, contact, finisher impact, dash and phone attack reviewed.

Update button (owner's request, D-025)

- The Android app checks GitHub for a newer test build, marks the Update button, and downloads and
  installs it on a tap. Native plugin `AppUpdaterPlugin.java`; web side `platform/updater.ts` and
  `ui/updateButton.ts`. Touch hints moved to the top-left corner.

Phase 2: Spells and reactions

- sim: projectiles (circles and wave fronts), 8 statuses, 8 reactions from a table, ground zones
  (oil, grass and vines, steam), one damage pipeline, casting with cooldowns and cancels, ultimate
  meter, Arcane Staff (hold-to-fire bolts, Mana Burst), Fireball, Ice Shards, Frost Nova, Chain
  Lightning, Blink, Tidal Wave, Blade Tempest; Training arena props and 8 dummy posts.
- presentation: projectile sprites and trails, lightning bolts, explosions with scorch marks,
  novas, blink bursts, wave spray, steam, burning grass, status looks on dummies (ice shell,
  burning glow, wet and oiled tints), one-word localized reaction popups, element-coloured damage
  numbers, Blade Tempest blades, cast circles, the staff.
- sound: 18 synthesized spell and reaction sounds; each reaction has its own sting.
- controls and HUD: spell bar with key glyphs and cooldown wipes on keyboard and gamepad; touch
  spell arc with drag aim, ground indicator and cancel zone; ultimate fill ring; loadout button.
- tests: 106 unit tests (every reaction table-driven and played in the Training arena with real
  inputs; determinism with every loadout); e2e adds Ignition, Conduction, ultimate and touch cast.

Phase 3: Enemies, the Ember Forge and the Battleground (with D-028 to D-031)

- sim: 5 enemy species and the Cinderhulk boss, grid navigation (A*, flow field, line of sight),
  attack tokens, telegraphs, the Gauntlet run (rooms, waves, director, boons), 36 boons (16
  wired), lava, marks, meteors, rings and frost zones, barrels, blocks, braziers.
- combat (TSB feel, D-030): 4-hit combo with launcher, flinch, wall-bang, guard and parry.
- Battleground: 4-fighter free-for-all, rounds, bots with 4 difficulties.
- presentation: baked enemy art, spawn portals, danger-red telegraphs, boss bar with phase
  notches, room and round cards, boon cards, results screens, scoreboard, health bars over
  rivals, knocked-out look, hurt flash, camera leans toward the boss; menu with the loadout chip
  and a Menu button for touch.
- sound: 17 new synthesized sounds (parry, block, wall impact, enemy voices, boss slam and roar,
  meteors, room clear, boon, round, victory, defeat, hurt) with haptics.
- tests: 120 unit tests incl. full bot runs of the Gauntlet; e2e adds menu, Gauntlet, boons,
  Battleground and menu-button tests (42 e2e in all). Screenshots of menu (en/he), Gauntlet,
  boons, boss, victory, Battleground (en/he) and phone reviewed.

Phase 4 (first part, D-032)

- Character rig with procedural animation and a verlet cape; touch Guard button; Guard in the
  keyboard and gamepad hints; generative music (Ember Forge theme with 5 stems, menu theme),
  intensity by game state, ducking (rendered after the first gesture); bot difficulty chip in
  the menu; launched fighters fly and tumble; 0.25x slow motion for 0.6 s on the last kill of a
  round or room.
- Settings panel (music, sound, screen shake, vibration; saved); Android back button opens the
  menu.

## In progress

Phase 4 and 5 are partly done (rig, music, settings, back button). Not started: light map and
post FX, quality tiers and the bench, saves and progression, tutorial, local multiplayer on one
device, online play (Phase 7), PWA and desktop builds (Phase 8), more biomes (Phase 9).

## Next

Phase 4 art and audio pass, then menus and saves (Phase 5): see docs/PLAN.md.

## Known issues and notes

- Not yet tested on a real phone, desktop GPU or physical gamepad by a person: Phase 0 report asks
  for that check.
- GitHub Pages is not enabled yet (Settings > Pages > Source: GitHub Actions), so the web build
  is not deployed; the APK workflow works.
- Headless CI renders WebGL in software, so frame rates there say nothing about real devices;
  `npm run bench` (Phase 4) will measure CPU budgets and real-device runs cover the GPU.
- The decorative border is plain; it gets carved ornament in the Phase 4 art pass.
- Floor tiles are regular; Phase 4 adds per-biome materials, decals and the light map.
- PWA, offline and install flow arrive in Phase 8.
- Feel numbers (hit-stop, shake, knockback) and spell numbers are tuned by eye in headless
  screenshots; they need a play test on a real phone and PC.
- Statuses show on dummies; fighters do not show them yet (only dummies can be hit until
  enemies arrive in Phase 3). The weapon skill has no touch button yet (Arcane Staff only).
- 20 of the 36 boons are listed but not yet offered (their effects come with Phase 9 content).
- Without WebGL, PixiJS falls back to its Canvas 2D renderer: Phase 0 runs fine there (checked
  in a WebGL-less viewer: about 56 fps, no errors), but meshes and filters from Phase 1 on will not
  draw. Phase 4: detect the canvas renderer, force the Low tier and tell the player.
- Android: the back button opens the menu, closes panels, and from the menu sends the app to
  the background; haptics plugin in Phase 8; store signing and Play listing in Phase 10.
- A private preview page of this build exists (CSP-safe preview mode); GitHub Pages replaces it
  once a repository is set up.
