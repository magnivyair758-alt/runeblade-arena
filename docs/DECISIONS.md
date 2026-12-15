# Decisions

Each entry: the decision, the options considered and the reason. Newest last.

## D-001 TypeScript 6.0.3, not 7.0.2 (Phase 0)

- Options: TypeScript 7.0.2 (latest, native compiler); TypeScript 6.0.3.
- Chosen: 6.0.3. typescript-eslint 8.75 (latest) supports `typescript >=4.8.4 <6.1.0`; its TS 7
  support targets 7.1 pre-releases only. Type-aware linting matters more than compiler speed here.
- Revisit when typescript-eslint supports a stable TypeScript 7.

## D-002 Struct of arrays for entity storage (Phase 0)

- Options: an ECS library, a hand-written ECS, struct of arrays per archetype.
- Chosen: struct of arrays (`sim/actors.ts`), one store per archetype. Zero allocations,
  deterministic iteration, trivial hashing, snapshotting and prediction copies. See ARCHITECTURE.md.

## D-003 Menus in vanilla TypeScript (Phase 0)

- Options: vanilla TypeScript with small DOM helpers; Preact.
- Chosen: vanilla TypeScript. No dependency, smallest bundle, direct control of focus, `dir` and
  bidi isolation. Revisit only if menu code becomes hard to maintain.

## D-004 Deterministic math module and lint-enforced sim purity (Phase 0)

- Engine `Math.sin/cos/atan2/pow` may differ in the last bits between browsers. `core/dmath`
  provides table/polynomial trig from IEEE-exact operations; ESLint bans engine trig,
  `Math.random`, timers and DOM in `src/sim` and `src/content`.

## D-005 `noUncheckedIndexedAccess` off (Phase 0)

- With it on, every typed-array read is `number | undefined`, which floods hot loops with `!` or
  `?? 0`. Typed arrays are bounds-safe by construction here; arrays of objects are checked
  explicitly (`length` guards).

## D-006 Debug, preview and production build modes (Phase 0)

- `__DEBUG__` gates `src/debug` behind a dynamic import, so production bundles contain no debug
  code (checked by grep). E2E tests and screenshots use the debug build and its test hooks
  (`window.__runeblade`) for exact, frozen-time control. `--mode preview` adds `__CSP_SAFE__`
  (imports `pixi.js/unsafe-eval`) for hosts whose Content Security Policy blocks eval.

## D-007 Playwright browser channel (Phase 0)

- CI installs Playwright's Chromium. Environments that cannot download it use an installed Chrome
  with `PW_CHANNEL=chrome`. Headless Chromium renders WebGL with SwiftShader (software); its
  "GL Driver Message" console warnings are filtered in tests as environment noise.

## D-008 lightningcss (MPL-2.0) allowed as a build-only exception (Phase 0)

- Vite 8, which the spec mandates, depends on lightningcss for CSS minification. MPL-2.0 is not on
  the spec's permissive list but is not GPL, AGPL or unknown, applies per file, and nothing of it
  ships in the game. The license script allows it only as a dev dependency and lists it under
  "Reviewed exceptions". Shipped packages get no exceptions. Flagged to the project owner.

## D-009 Blue Oak Model License accepted as permissive (Phase 0)

- BlueOak-1.0.0 (minimatch, via ESLint) is an OSI-approved permissive license comparable to MIT.

## D-010 Phase 0 sandbox arena (Phase 0)

- "Training Sanctum", 2400 x 1440 units (25 x 15 tiles of 96), a little larger than the
  1920 x 1080 view so the follow camera and walls are exercised. It becomes the Training arena.

## D-011 Hosting before a GitHub repository exists (Phase 0)

- The CI workflow deploys to GitHub Pages once the project is pushed to a repository with Pages
  enabled (Settings > Pages > Source: GitHub Actions). Until then, test builds are shared as a
  private preview page built with `--mode preview`.

## D-012 Icons from the rune code via an SVG recorder (Phase 0)

- `tools/svgRecorder.ts` implements the drawing calls the rune code uses and records SVG paths,
  so the favicon (and later PWA and store icons) come from the same code as the in-game sigils.
- Rune art avoids 5- and 6-point stars, which read as real-world symbols; sigils use 8 points.

## D-013 Keyboard by physical key code; arrows also move player 1 in solo (Phase 0)

- `KeyboardEvent.code` keeps WASD in place on Hebrew and other layouts. In local multiplayer
  (Phase 6) the arrow keys move to player 2 as SPEC §10.1 says.

## D-014 Frame cap by due time (Phase 0)

- The cap schedules frames by due time instead of "skip if too soon", giving a steady 60 fps on
  90, 120 and 144 Hz displays. A 1e-6 ms tick epsilon absorbs timestamp rounding so 60 Hz
  displays get exactly one tick per frame.

## D-015 Gamepad API failures disable the gamepad silently (Phase 0)

- Some hosts (cross-origin frames without `allow="gamepad"`) make `getGamepads()` throw. The
  source then turns itself off; the debug overlay shows "gamepad blocked".

## D-016 System fonts until Phase 5 (Phase 0)

- Phase 0 has almost no text. Rubik, Cinzel and Frank Ruhl Libre (OFL, self-hosted) arrive with the
  menus in Phase 5, subset to Latin and Hebrew.

## D-017 Renderer fallback order (Phase 0)

- `preference: 'webgl'` lets PixiJS fall back to WebGPU, then Canvas 2D, instead of failing. The
  Canvas fallback keeps the game playable on rare devices without WebGL, at reduced effects
  (no filters or meshes). Verified in Phase 0 in a viewer with WebGL disabled.

## D-018 Capacitor 8.7.1, not 9.2.0 (Android packaging, moved up from Phase 10)

- Options: Capacitor 9.2.0 (latest, 9.0.0 released 30 November 2026); Capacitor 8.7.1 (latest 8.x,
  still maintained, released 11 December 2026).
- Chosen: 8.7.1. The spec's stack and requirements (Android Studio Otter, Node 22) name Capacitor 8,
  and 9 is two weeks old. Upgrade deliberately in Phase 10 after reading its migration guide.
- The owner asked for an APK right after Phase 0, so Android packaging was pulled forward.

## D-019 Shared debug signing key in the repository

- `android/app/debug.keystore` (password `android`) signs every test APK, locally and in CI, so a new
  build installs over the previous one instead of failing on a signature mismatch. It is not a
  secret and grants nothing. Store releases (Phase 10) use a separate key that is never committed.

## D-020 Android app shape

- App id `app.runeblade.arena` (changeable before any store release), landscape only
  (`sensorLandscape`), system bars hidden with swipe-to-peek, screen kept on in `MainActivity`,
  dark launch theme, Hebrew app name in `values-iw`. Capacitor's SystemBars plugin handles
  edge-to-edge insets (`insetsHandling: css`), which the game's `env(safe-area-inset-*)` CSS uses.
- Icons and splash screens are rendered from the rune emblem by `npm run android:assets`
  (Playwright rasterizes the SVGs) and committed.
- The back button still closes the app; it opens the pause menu once that exists (Phase 5).

## D-021 Where the APK is built

- The Android SDK and Google's Maven repository are not reachable from the agent's workspace, so
  the APK builds either in GitHub Actions (`.github/workflows/android.yml`, free for public
  repositories, publishes a pre-release per build) or on any machine with Android Studio
  (`npm run build:android`).

## D-022 Combat feel model (Phase 1)

- Attacks are frame data in `content/weapons.ts` (startup, active, recovery ticks; arc radius and
  half-angle; damage, knockback, poise; lunge). A Swing event fires at the first active tick; hits
  are tested every active tick against a per-swing hit mask so each target is struck once.
- Hit-stop freezes the whole world in single player (light 3, heavy 5, kill 8 ticks) because that
  reads best; with two or more players only the attacker and the target freeze, so nobody else's
  game stutters. Input pressed during hit-stop is buffered (120 ms) and fires when it ends.
- Recovery cancels into Dash or the next combo step; the finisher must finish its recovery.
- Dummies take 60% knockback, regain poise after 1.5 s, refill after 2 s and drift home.

## D-023 Sound is synthesized, not sampled

- Every sound is a recipe of oscillators, filtered noise, FM and envelopes rendered once at load
  with OfflineAudioContext into 2 to 5 variants each, normalized to -3 dBFS. No audio files, no
  licensing question, about 150 ms of load time. Playback varies pitch ±6% and level ±2 dB and
  never repeats the last variant; 4 voices per sound, 32 in all, lowest priority stolen first.
- Buses SFX, UI, Ambience, Music feed a limiter (compressor at -3 dB, ratio 20). The context is
  created and resumed on the first gesture and suspended while the page is hidden.

## D-024 Touch layout

- Attack (radius 44 CSS px) and Dash (34) sit bottom right, inside the safe-area insets, with a
  30% larger touch target. A tap on Attack aims at the nearest target in a 70-degree cone ahead
  (460 units); dragging from Attack more than 18 px aims by hand. On touch, control hints move to
  the top of the screen so they never cover the buttons or the joystick.

## D-025 In-app update button (Android test builds)

- Requested by the owner. The Android app shows an Update button in the top corner. At start it
  asks the public GitHub releases API (no account, no key, no cost) for the newest
  `android-build-N` pre-release and turns gold when N is above the installed build
  (version code modulo 1000). A tap downloads the APK into the app cache through the native
  `AppUpdater` plugin and opens Android's installer; Android always asks the player to confirm,
  and the first time it asks to allow installs from this app (REQUEST_INSTALL_PACKAGES).
- Only https downloads under this repository's release path are accepted, in both TypeScript and
  Java. The request sends nothing about the player; it reveals the device's IP address to GitHub,
  as any download from the Releases page does. The web build has no button: it is always current.
- Store builds (Phase 10) drop this button; the store handles updates.

## D-026 Spells, statuses and reactions (Phase 2)

- One damage pipeline (`sim/systems/damage.ts`) serves blades, bolts, spells, blasts and damage
  over time: reaction check, shield, damage, poise, knockback, status, ultimate meter, hit-stop,
  events, then the reaction's aftermath. Reactions are a table (`sim/systems/reactions.ts`),
  first match wins, one reaction per hit, chains at most 3 deep.
- Numbers the spec leaves open, chosen and kept in `content/`: Frost Nova radius 170; Ice Shards
  16-degree fan, 1 Chilled stack each (three point-blank shards freeze); Chain Lightning picks the
  nearest target within 45 degrees of the aim and jumps 230 units; Tidal Wave 240 units wide, 560
  long; Mana Burst radius 160, 6 damage; Blade Tempest blades orbit at 92 units, 1.1 turns per
  second, and hit each target at most every 0.4 s; Arcane Staff bolts fire about 4 per second
  while Attack is held. Fire on a Wet target uses up the water instead of burning.
- Ignition also comes from fire touching an oil puddle; fire touching grass or vines starts
  Wildfire, which jumps to touching patches after 0.35 s. Used oil and burnt grass grow back
  after 8 s in Training. Steam clouds burn 2 per second and hide what is inside them.
- Training: three loadouts cover every reaction from one loadout each (Spellblade from SPEC §5.4,
  Elementalist, Stormcaller); a corner button switches between them, applied between ticks like
  a menu choice. The ultimate charges by itself (25 per second), never while it is cast or runs.
- Presentation: one popup per reaction type per half second, so a chain through a group shows
  one word; bursts and stings still play for each.

## D-027 Touch spell buttons

- Three spell buttons in an arc around Attack, the Ultimate above them, Dash further left. A tap
  quick-casts with smart aim; a drag shows a ground indicator in the spell's colour and casts
  where it points on release; releasing over the cancel zone (an X above the arc) cancels. Spells
  cast on release, so the press reaches the simulation as one frame with its aim.

## D-028 Working without stops; The Strongest Battlegrounds as the feel reference

- 15 December 2026, owner's request: do the remaining work in one go instead of stopping for
  "next" after every phase, add what seems good, and take the feel of the Roblox game The
  Strongest Battlegrounds (fast melee combos, knockback, block, awakening) but with spells.
- Taken as a reference for feel only. No name, character, move, art, sound or UI of that game is
  used; every name and asset here is original (SPEC rule on original IP still holds).
- Phases still end with checks, e2e and reviewed screenshots and get committed; the report is
  one combined report at the end.

## D-029 Gauntlet, enemy AI and balance

- Enemies: Husk (melee lunge), Slinger (ranged, leads its shots), Bulwark (frontal guard, broken
  by heavy hits or from behind), Hexer (ground marks, flees), Sparkling (swarm, fuse), and the
  Cinderhulk boss (3 phases, slams with shock rings, lava pools, meteors, forge vents that open a
  2.2 s damage window, roars). Numbers in `content/enemies.ts`.
- Navigation: 80-unit grid inflated by fighter radius; A* for single paths, one multi-source flow
  field for swarms, line-of-sight checks for shooters. At most 2 enemies attack at once (attack
  tokens), so crowds circle instead of stacking.
- Ember Forge run: 3 rooms of 4-5 waves on a budget director (spends wave budget on the room's
  species, next wave when few are left or the wave timer runs out), then the boss room; clearing
  a room heals 25% and offers 3 boons out of 36 (16 wired now, the rest listed but not offered).
- Balance from bot runs: an immortal bot clears every seed in about 5-6 minutes; human estimate
  9-11 minutes. Slinger shots were softened and the boss raised to 5,200 health after runs.

## D-030 TSB-style melee

- Runeblade combo is 4 hits; the 4th is a launcher (knockback 720). Light hits make fighters
  flinch for 0.22 s so combos connect.
- Wall-bang: a body knocked into a wall or block at 520+ units per second takes 6 damage, is
  stunned 0.35 s and bounces back at 35% speed.
- Runeblade Guard (hold the skill button): blocks 80% of a hit within 80 degrees in front at 35%
  move speed. Starting the guard within 0.18 s of a hit parries it instead: no damage, the
  attacker staggers 0.9 s, projectiles reflect, heavy hit-stop and a bright ring.

## D-031 Battleground and bots

- Free-for-all of 4 fighters in the Forge Pit; last one standing takes the round; first to 3
  rounds wins. Rounds reset the arena and fighters; knocked-out fighters stay as dim husks.
- Bots (`game/bots.ts`) run outside the simulation and write ordinary input frames, so they work
  the same offline and (later) as stand-ins online. Four difficulties by reaction time (180 ms to
  90 ms). Bot names are invented (Ashwick, Vela, Thorne).
- Modes start from a menu (Gauntlet, Battleground, Training); the game pauses behind it. A link
  may name a mode (`?mode=gauntlet`), which tests and screenshots use.

## D-032 Character rig and generative music (Phase 4, first part)

- Fighters are hooded rune knights: baked parts (legs, torso, arms, hood front and back, eye
  glow), drawn 1.2x so they read on phones, with a walk cycle, bob, lean, breathing, dash
  stretch, swing anticipation and follow-through, a raised guard with a light arc, a stagger
  wobble, a white silhouette flash on hit, and a 6-point verlet cape (MeshRope) in the team
  colour. Faces stay hidden in the hood: no skin tones, nothing to copy, kid-safe.
- Music: Ember Forge theme in D Phrygian at 116 BPM, 8 bars, stems pad, bass, percussion,
  plucked arpeggio (Karplus-Strong computed in code) and a boss layer of war drums; a menu theme
  in A Aeolian at 76 BPM with FM bells. Stems render offline in the background (about 6 s on a
  slow machine), are levelled to a loudness per stem and fold their tails so loops are seamless.
  Intensity 0-3 fades stems on bar lines; big impacts duck the music 6 dB for 300 ms.

## D-033 Simpler game and screens (owner's request, 15 December 2026)

- The owner asked for a much simpler game and simpler menus, keeping the menu with 3 modes.
- One hero, one loadout (Spellblade): the loadout chip is gone. The player sees 2 spells (Frost
  Nova, Ice Shards) plus attack, dash, guard and the ultimate; the simulation keeps 3 spell
  slots, used by bots (`config/controls.ts` SPELL_SLOTS).
- A cleared Gauntlet room grants a random boon at once, named on a card; no choice screen
  (`RUN_TIMING.autoBoon`).
- Menu: Battleground first, 3 modes in one row with one-line descriptions, a Settings button;
  bot difficulty moved into Settings.

## D-034 Sword fights (owner's request, 15 December 2026)

- Everyone fights with the sword: bots all use the Spellblade loadout.
- Dash: 300 units over 0.34 s (was 170 over 0.16 s), steerable in flight with the stick
  (9 per second), 0.2 s invulnerable, 1 s cooldown.
- A hit fighter cannot attack for 0.5 s (was 0.22 s), so the 4-hit combo, whose 4th hit
  launches, connects.
- The guard blocks all damage in front (was 80%); a timed guard still parries.
- Swings already strike every target in their arc at once.

## Pending

- Phase 7: unreliable channel. Use a negotiated `RTCDataChannel` (`id: 7`, unordered,
  `maxRetransmits: 0`) if the installed Trystero exposes the peer connection; otherwise Trystero
  actions plus 7-input redundancy. Decide after reading the installed Trystero README.
- Phase 8: vite-plugin-pwa 2.0.0 lists Vite ^8 in its peer range (checked in Phase 0).
