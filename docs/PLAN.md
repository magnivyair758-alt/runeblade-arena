# Plan

How SPEC.md gets built: architecture, modules, risks and the tasks of each phase. The MVP, a complete
and polished solo game, is the end of Phase 5. Every phase ends with a playable build, green checks,
reviewed screenshots, a commit and a short report; the next phase starts on "next".

## Architecture in one paragraph

A pure TypeScript simulation steps at a fixed 60 Hz on struct-of-arrays state and emits events.
Every input source (devices, bots, replays, network) produces the same 6-byte InputFrame per player
and tick. PixiJS draws interpolated state with art baked from code at load; Web Audio plays
synthesized sounds rendered at load; DOM menus handle text, RTL and accessibility. Online play runs
the same simulation on the room creator's device and streams quantized snapshots over WebRTC
found through Trystero's public relays. Details: ARCHITECTURE.md.

## Modules

| Module                                                                    | Phase   | Contents                   |
| ------------------------------------------------------------------------- | ------- | -------------------------- |
| core/loop, rng, dmath, pool, events, inputFrame, frameStats               | 0       | done                       |
| sim/actors, world, step, hash, systems/movement                           | 0       | done                       |
| sim/systems: combat, hitboxes, spatial hash, dash, cancels, buffer, poise | 1       |                            |
| sim/systems: projectiles, statuses, reactions, zones                      | 2       |                            |
| sim/systems: ai, spawning, wave director, hazards, bosses                 | 3       |                            |
| content/weapons, spells, ultimates, statuses, reactions                   | 1-2, 9  |                            |
| content/enemies, bosses, boons, arenas, presets                           | 3, 9    |                            |
| input/* (keyboard, mouse, gamepad, touch, manager, bindings)              | 0       | done; touch buttons in 1-2 |
| input/rebinding, layout editor, device assignment                         | 5, 6, 8 |                            |
| render/app, viewport, camera, interpolation, frame, bake/*                | 0       | done                       |
| render/particles, trails, lightning, decals, damage numbers               | 1-2     |                            |
| render/rig (character parts, verlet capes), light map, post FX, tiers     | 4       |                            |
| audio/engine, mixer, buses, voices, recipes, variation                    | 1       |                            |
| audio/music sequencer, stems, reverb                                      | 4       |                            |
| ui/i18n, shell                                                            | 0       | done                       |
| ui/menus, settings, HUD, accessibility, colorblind, pseudo-loc            | 5       |                            |
| platform/storage, device, fullscreen, touchDefense                        | 0       | done                       |
| platform/saves (IndexedDB, versioned binary, export/import)               | 5       |                            |
| platform/pwa, haptics, wake lock, Capacitor bridges                       | 8, 10   |                            |
| net/transport (Loopback, Trystero), codec, snapshots, prediction, lobby   | 7       |                            |
| modes/gauntlet, versus, training, tutorial, attract, daily                | 3, 5, 6 |                            |
| debug/overlay, testHooks; network overlay and simulator                   | 0, 7    | done; net tools in 7       |

## Risks and mitigations

| Risk                                                                                 | Mitigation                                                                                                    |
| ------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------- |
| Mobile GPU fill rate (additive particles, bloom, light map)                          | Quality tiers, half-resolution bloom, particle budgets per tier, auto downgrade, real-phone checks each phase |
| Procedural art not reaching "commercial indie"                                       | Screenshot loop every visual change; art-direction checklist; override manifest for real assets later         |
| Synthesized audio sounding thin                                                      | Transient/body/tail layering, offline-rendered variants, mix targets, listening passes; overrides             |
| Public signaling relays flaky or blocked                                             | Switchable Trystero strategies, optional TURN, plain-language errors, local play fallback                     |
| Unreliable WebRTC channel not exposed by Trystero                                    | Negotiated data channel if possible, else 7-input redundancy (D-pending)                                      |
| Desyncs and mispredictions                                                           | Host authority; deterministic sim and hash tests; Loopback netcode tests with latency, jitter, loss           |
| iOS Safari limits (no vibrate, no iPhone fullscreen, audio unlock, storage eviction) | Feature detection, `storage.persist()`, save export, PWA install instructions                                 |
| Content scope (6 weapons, 14 spells, 4 ultimates, 36 boons, 3 bosses)                | Everything is data; systems built once; bots balance presets headlessly                                       |
| Bot balance 40-60%                                                                   | Headless bot-versus-bot runs in Node, tuning only in content data                                             |
| Bundle and load time on 4G                                                           | Art and audio generated at load, lazy chunks, subset fonts, size budget in CI                                 |
| CI has no GPU                                                                        | CPU budgets measured in CI; GPU budgets checked on real devices                                               |
| Licenses                                                                             | Generated THIRD_PARTY_LICENSES.md, rejection of GPL family in `npm run check` (D-008 exception)               |
| Hebrew bidi in menus                                                                 | Logical CSS properties, `dir="ltr"` islands for keys and numbers, pseudo-localization test                    |
| Store costs                                                                          | Web and PWA first (free); Android debug APK; App Store needs a paid account, so iOS ships as PWA              |

## Phases

### Phase 0: Foundations (done)

Repo and tooling, docs, fixed-step loop, PixiJS boot, input to InputFrame, debug overlay, CI and
Pages deploy. Done when a glowing placeholder fighter moves with keyboard, gamepad and touch
joystick at 60 FPS, `npm run check` passes and the deployed page loads.

### Phase 1: One perfect hit (done)

- Attack data model (startup/active/recovery, hitbox shapes, damage, knockback, poise, hit-stop,
  status, VFX and SFX ids); Runeblade 3-hit combo; dash with i-frames; cancels; 120 ms buffer.
- Spatial hash (128-unit cells), circle/arc/capsule/ray narrow phase; training dummy.
- Sim events; hit-stop rules (global solo, local to attacker and victim in multiplayer).
- Trauma shake, hit flash, pooled particles, swing trails, damage numbers, dust puffs, afterimages.
- Audio engine (one context, buses, limiter, voices, variation) and 6 layered sounds.
- Touch Attack and Dash buttons with smart auto-aim.
- Done when hitting the dummy feels punchy within 10 seconds and screenshots pass review.

### Phase 2: Spells and reactions (done)

Projectile system, 8 statuses, 8 reactions, Arcane Staff, Fireball, Ice Shards, Frost Nova, Chain
Lightning, Blink, Tidal Wave, Blade Tempest; spell buttons with drag-aim and cancel zone; lightning,
frost and water VFX; reaction popups and stings. Done when every reaction can be triggered in
Training and has a table-driven test.

### Phase 3: Enemies and the first biome (done, with the Battleground)

Husk, Slinger, Bulwark, Hexer, Sparkling; state machines, steering, A* and flow field, attack
tokens; wave director and rooms; 36-boon data with the first set wired; Ember Forge arena with
hazards; Cinderhulk with 3 phases. Done when a full biome run is fun and takes 10 to 15 minutes.

### Phase 4: Art and audio pass

Character rig and procedural animation, verlet capes, defeat dissolve, light map, decals, bloom and
post FX, quality tiers with auto scaling, all MVP sounds, generative music v1, `npm run bench`.
Done when screenshots look like a shipped indie game and the bench passes on Medium.

### Phase 5: Menus, progression, saves, languages (MVP)

All screens, settings, accessibility options, colorblind modes, full Hebrew RTL menus, tutorial,
XP and unlocks, achievements, versioned saves with export and import, self-hosted fonts,
hard-coded string test and pseudo-localization. Done when a new player goes from first launch to a
finished run without help, in either language.

### Phase 6: Local multiplayer and bots

Join screen and device assignment, shared multi-target camera, Versus modes, bots at four
difficulties, 100 headless bot matches and preset balance tests. Done when 4 local players finish a
Versus match and the bot tests pass.

### Phase 7: Online multiplayer

NetTransport (Loopback, Trystero), binary codec, rooms by code, link and QR, lobby, snapshots with
delta compression, prediction and reconciliation, interpolation, failure handling, network overlay
and simulator. Done when a phone and a PC on different networks finish a smooth 2v2, also with
120 ms of simulated latency.

### Phase 8: Mobile and offline polish

Touch layout editor, haptics, safe areas, wake lock, PWA install and update flow, offline test,
low-end tuning. Done when the offline test passes and a real mid-range phone holds 60 FPS on Medium.

### Phase 9: Full content

Remaining weapons, spells and ultimates, Stormspire, Frost Hollow and Verdant Ruins, two more bosses,
all 36 boons, cosmetics, 40 achievements, balance pass. Done when sections 5 and 6 are in, tested
and tuned.

### Phase 10: Ship

Android build, iOS project, desktop builds, itch.io zip, README, credits, licenses, store icons and
screenshots. Done when every item of SPEC §19 is checked.
