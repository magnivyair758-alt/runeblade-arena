# Architecture

A pure, deterministic simulation sits at the centre. Input, bots and (later) the network only feed
InputFrames into it; rendering, audio, haptics and UI only read from it.

```
 keyboard / mouse / gamepad / touch      bots (Phase 3+)      network (Phase 7)
              \                              |                    /
               +--------> InputFrame per player and tick <-------+
                                     |
                          sim/stepWorld(world, inputs)        pure TypeScript, 60 Hz
                                     |
                 world state (typed arrays) + events (Phase 1+)
                                     |
          +------------------+-------+--------------+-----------------+
          |                  |                      |                 |
   render (PixiJS)     audio (Web Audio)     haptics (Phase 4+)   UI (DOM, i18n)
```

## Folders

| Folder                     | Role                                                                                  | May import                    |
| -------------------------- | ------------------------------------------------------------------------------------- | ----------------------------- |
| `config/`                  | game config (SPEC §0), engine constants, quality tiers, colour language               | nothing                       |
| `core/`                    | fixed-step loop, seeded RNG, deterministic math, pools, event bus, InputFrame codec   | config                        |
| `content/`                 | data only: tuning (Appendix A), arenas; later weapons, spells, enemies, boons         | config, core                  |
| `sim/`                     | pure world state and systems                                                          | config, core, content         |
| `input/`                   | devices to InputFrame; last-used device tracking                                      | config, core, content         |
| `render/`                  | PixiJS setup, layers, camera, baked art, views of sim entities                        | everything above              |
| `ui/`                      | DOM shell, i18n, styles                                                               | config, input types, platform |
| `platform/`                | storage, device detection, fullscreen, touch defenses (later PWA, haptics, wake lock) | config                        |
| `debug/`                   | overlay and test hooks; dev, debug and preview builds only                            | everything                    |
| `audio/`, `net/`, `modes/` | arrive in Phases 1, 7 and 3                                                           |                               |

ESLint enforces the purity of `sim/` and `content/` (no DOM, timers, wall clock, engine trig or
`Math.random`; no imports from presentation folders).

## Fixed-step loop

`core/loop.ts` accumulates real time and runs whole 60 Hz ticks, at most 5 per frame; the rest of
a long stall is dropped (the game slows down instead of spiralling). Each displayed frame renders
once with `alpha`, the fraction of the next tick already elapsed; `render/interpolation.ts` blends
the previous and current positions with it. The loop takes timestamps from outside, so tests and
the screenshot script drive it with an exact virtual clock. A frame cap (`maxFps`, 60 on phones)
skips whole frames by due time, which gives a steady 60 on 90, 120 and 144 Hz displays.

## Entity storage: struct of arrays

`sim/actors.ts` stores every combat actor (fighters now; enemies and bosses later) as an index into
typed arrays (`x`, `y`, `vx`, `vy`, `aim`, `radius`, ...). Projectiles, zones and pickups will get
their own stores. Why: deterministic and allocation-free, trivially hashed for desync checks,
copied with `TypedArray.set` for prediction and interpolation, and quantized straight into
snapshot packets. A `generation` counter per slot tells presentation when a slot was reused.

## Determinism

Same seed + same inputs = same state hash (`sim/hash.ts`), tested over 3,600 ticks. Rules:
seeded `core/rng` (sfc32) only; trig through `core/dmath` (table and polynomials built from

- - - / and sqrt, which IEEE 754 makes identical on every engine); angles as uint16; systems run
      in a fixed order. Online play is host-authoritative, so this is a correctness and testing tool
      rather than a lockstep requirement.

## Input

Each device fills a `DeviceSample`; `input/inputManager.ts` sums movement (clamped to the unit
circle), ORs buttons, resolves aim for the last-used device (mouse: from the fighter's on-screen
orb to the cursor; gamepad: right stick; touch: movement direction, smart aim in Phase 1) and
quantizes everything into an `InputFrame`. Device logic is pure and unit-tested
(`sampleKeyboard`, `samplePad`, `TouchJoystick`); DOM adapters are thin.

## Rendering

PixiJS v8, WebGL 2 by default. Layers in SPEC §7.5 order inside a camera-transformed render group
(`world`): floor, decals, shadows, ground glow (additive), actors (y-sorted), projectiles,
additive effects; then screen-space frame (vignette and decorative border) and HUD. All art is
drawn with Canvas 2D at load into canvas-backed, mipmapped textures (`render/bake/`), which
PixiJS re-uploads by itself after a lost WebGL context. The fixed 1920x1080 view is fitted and
centred (`render/viewport.ts`); extra screen area becomes decorative border, never more arena.

## Build modes and tooling

| Mode        | Command                     | Debug tools | CSP-safe | Output                          |
| ----------- | --------------------------- | ----------- | -------- | ------------------------------- |
| development | `npm run dev`               | yes         | no       | served                          |
| production  | `npm run build`             | stripped    | no       | dist/                           |
| debug       | `npm run build:debug`       | yes         | no       | dist-debug/ (e2e, screenshots)  |
| preview     | `vite build --mode preview` | yes         | yes      | dist-preview/ (sandboxed hosts) |

The favicon (and later the app icons) is generated at build time by running the in-game rune
code against `tools/svgRecorder.ts`, a canvas stand-in that records SVG paths.

## Testing

- Vitest: core math, RNG, loop, pools, events, InputFrame codec, movement, determinism, input
  mapping, viewport, camera, interpolation, i18n parity.
- Playwright (desktop Chrome and a mid-range Android phone in landscape): boot without console
  errors, exact 60 ticks per second, fixed view, context-loss recovery, keyboard speed, mouse aim,
  stubbed gamepad, multi-touch joystick via the DevTools protocol, portrait rotate screen,
  Hebrew RTL switching and persistence.
- `npm run shots`: frozen-time screenshots for visual review.
