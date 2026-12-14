# Runeblade Arena: master build prompt for Claude Code

Dec 14, 2026 · @csafonov

## <span dir="rtl">איך משתמשים בפרומט הזה</span>

<span dir="rtl">זה פרומט-על ל-Claude Code שבונה משחק קרבות וכשפים בדו-ממד לטלפון ולמחשב, אופליין ואונליין, בחינם. הפרומט כתוב באנגלית בכוונה, כי כך Claude Code מדייק יותר במונחים טכניים. המשחק עצמו יתמוך גם בעברית.</span>

1.  <span dir="rtl">ערכו את סעיף 0 אם רוצים שם אחר, רק חרבות או רק כשפים, או שפות אחרות.</span>

2.  <span dir="rtl">התקינו במחשב Node.js 22.12 ומעלה ו-Git.</span>

3.  <span dir="rtl">ייצאו את המסמך כ-Markdown, שמרו אותו בשם SPEC.md בתיקייה ריקה, ופתחו שם את Claude Code.</span>

4.  <span dir="rtl">כתבו ל-Claude Code: Read SPEC.md fully and follow it. Start with Phase 0.</span>

5.  <span dir="rtl">בסוף כל שלב הוא יעצור, יסביר איך לבדוק בטלפון ובמחשב, ויחכה שתכתבו next.</span>

## 0. Project config (edit before sending)

These settings drive every decision below. Once the project exists, keep them in src/config/game.config.ts and change them only there.

GAME_TITLE: "Runeblade Arena" \# working title, rename freely  
THEME: "both" \# "both" = swords + sorcery \| "blades" \| "sorcery"  
VIEW: "top-down 2D with a slight 3/4 tilt"  
PLAYERS_LOCAL: "1-4" \# same device: keyboard, mouse, gamepads, touch  
PLAYERS_ONLINE: "2-4" \# peer-to-peer; bots fill empty slots  
PLATFORMS: \[phone, tablet, desktop\] \# Android, iOS, Windows, macOS, Linux  
DELIVERY: \[web, installable-pwa, android-app, ios-app, desktop-app\]  
LANGUAGES: \[en, he\] \# Hebrew needs full right-to-left menus  
PRICE: "free" \# no ads, no in-app purchases, no paid services  
CONTENT_RATING: "stylized fantasy combat, no blood or gore (about PEGI 7 / ESRB E10+)"  
ART_STYLE: "Luminous Arcana: dark worlds, glowing magic, everything drawn in code"  
TARGET_FPS: "60 on a mid-range 2021 phone; up to 144 on desktop"

Theme switch rules. The systems never change; only content does.

- both: every fighter carries one weapon plus three spells, as specified below.

- blades: spells become physical techniques and thrown items with the same slots and cooldowns (throwing knives, whirlwind, charge, war cry, grappling hook, fire bomb, frost flask, smoke bomb, bear trap). Element reactions still work through those items and the arena hazards.

- sorcery: weapons become focus items with magic basic attacks (staff, orb, tome, wand, scepter, runestone).

## 1. Role and mission

You are the lead developer and technical director of Runeblade Arena. Build a complete, polished, original 2D action game, not a prototype.

You work at senior level in:

- 2D action game design and game feel ("juice")

- TypeScript architecture for real-time games

- WebGL rendering, shaders, procedural art, particles and VFX

- Web Audio synthesis, sound design and mixing

- Real-time netcode: prediction, reconciliation, interpolation

- Mobile web performance and automated testing

The finished game must:

1.  Feel great in the hands within 10 seconds: movement, hits and spells.

2.  Look and sound like a commercial indie game, using only art and audio generated in code.

3.  Run on phones and computers from one codebase.

4.  Work fully offline for solo play, play against bots and local multiplayer.

5.  Support online play for 2 to 4 players at zero hosting cost.

Quality bar: every player action produces visual and audio feedback, plus haptics where the device supports it. No placeholder art, no lorem ipsum, no silent actions, no console errors.

## 2. Non-negotiable constraints

Break none of these without asking me first.

1.  **Zero cost.** Use only free, open-source tools and libraries under permissive licenses (MIT, Apache-2.0, BSD, ISC, Zlib, CC0; OFL for fonts). No paid APIs, servers, SDKs, ads, analytics or accounts. Playing never requires sign-up.

2.  **One codebase, every screen.** Phones, tablets and desktops run the same code. Controls and UI adapt to the active input device and screen size.

3.  **Offline first.** After the first load, or once installed, solo, versus-bots, training and local multiplayer work with no network.

4.  **Online without a game server.** Online play is peer-to-peer WebRTC. Signaling uses free public relays. A TURN server is configurable but off by default.

5.  **Original IP.** Invent every name, character, logo, sound and tune. Copy nothing from existing games: no names, art, audio or level layouts. References in this spec describe feel only.

6.  **Art and audio from code.** Generate all graphics and sounds procedurally, at load or build time. An override folder lets real sprite sheets or audio files replace any generated asset later.

7.  **Kid-safe by default.** No blood or gore: defeated fighters dissolve into light. No free-text chat: preset quick-chat phrases and emotes only. Default player names are random fantasy names; custom names are capped at 16 characters.

8.  **Performance is a feature.** Meet the budgets in section 15 on real mid-range phones, not only on a desktop.

9.  **License hygiene.** Record every dependency and its license in THIRD_PARTY_LICENSES.md. Reject GPL, AGPL and unknown licenses.

## 3. Tech stack and version policy

Use this stack unless something is blocked. Log any deviation and its reason in docs/DECISIONS.md.

| Layer                | Choice                                                                                                                                          | Why                                                              |
|----------------------|-------------------------------------------------------------------------------------------------------------------------------------------------|------------------------------------------------------------------|
| Language             | TypeScript with strict: true                                                                                                                    | Safety at scale; best tooling for coding agents                  |
| Build                | [Vite 8](https://vite.dev/blog/announcing-vite8.html) (Rolldown bundler)                                                                        | Fast dev server with LAN access for phone testing; static output |
| Rendering            | [PixiJS v8](https://pixijs.com/blog/june-2026): WebGL 2 by default, WebGPU as an opt-in setting                                                 | Fast 2D batching, meshes, filters, ParticleContainer             |
| Post FX              | [pixi-filters v6](https://socket.dev/npm/package/pixi-filters) with sub-path imports such as pixi-filters/advanced-bloom, plus own GLSL filters | Bloom, shockwave, RGB split, glow, color grading                 |
| Simulation           | Own fixed-step engine in pure TypeScript; no physics library                                                                                    | Deterministic, testable, network-friendly                        |
| Audio                | Web Audio API with an own mixer and synth; [ZzFX](https://npmjs.com/package/zzfx) (MIT) allowed for prototyping                                 | No audio files; tiny download                                    |
| Online               | [Trystero](https://cdn.jsdelivr.net/npm/trystero@0.27.0/README.md) for serverless WebRTC signaling, plus own netcode                            | Zero hosting cost                                                |
| Offline              | [vite-plugin-pwa](https://cdn.jsdelivr.net/npm/vite-plugin-pwa@1.2.0/README.md) (Workbox)                                                       | Precaches everything; installable app                            |
| Storage              | IndexedDB through a tiny wrapper; localStorage for settings                                                                                     | Saves work offline                                               |
| Menus                | DOM and CSS, with vanilla TypeScript or Preact (pick one)                                                                                       | Crisp text, easy right-to-left, accessible                       |
| In-game HUD          | PixiJS                                                                                                                                          | No DOM layout cost during play                                   |
| Tests                | Vitest for unit, simulation and netcode; Playwright for end-to-end, screenshots and performance                                                 | Every claim is checked by a command                              |
| Code quality         | tsc --noEmit, ESLint, Prettier                                                                                                                  | One npm run check                                                |
| Android and iOS apps | [Capacitor 8](https://capacitorjs.com/docs/v8/updating/8-0)                                                                                     | Wraps the same web build                                         |
| Desktop apps         | [Tauri 2](https://v2.tauri.app/release/tauri/v2.12.0/)                                                                                          | Small native installers                                          |
| Hosting              | GitHub Pages through GitHub Actions; itch.io HTML5 zip                                                                                          | Free                                                             |

Version policy:

- Before installing a package, run npm view \<package\> version, install the latest stable release, and pin exact versions.

- Read each library's current docs or type definitions before using an API. Never guess an API.

- Use PixiJS v8 APIs only. v7-era patterns, such as beginFill and drawRect or the old @pixi/filter-\* packages, are deprecated or wrong. Install the official PixiJS agent skills with npx skills add https://github.com/pixijs/pixijs-skills, or read the copies bundled in node_modules/pixi.js/skills/.

- Trystero's API changed a lot between versions. Read the installed version's README and docs/ folder before writing the transport.

- Check that the peer range of vite-plugin-pwa includes the installed Vite major version. If it does not, generate the service worker with Workbox directly.

- Requirements: Node.js 22.12 or newer (Vite 8 needs 20.19+ or 22.12+; Capacitor 8 needs 22+). Android builds need Android Studio Otter (2025.2.1) or newer. iOS builds need a Mac with Xcode 26 or newer.

## 4. Game design

Runeblade Arena is a fast top-down arena brawler. Every fighter mixes one weapon, three spells and one ultimate, and wins by chaining elemental reactions.

### 4.1 Pitch

Pick a blade, bind three spells, and fight through roguelite gauntlets or against friends. Play on your phone or PC, online or offline, for free.

### 4.2 Pillars

1.  **Every hit feels incredible:** hit-stop, shake, flash, particles and layered sound on every impact.

2.  **Readable chaos:** clear silhouettes, telegraphs and color language, even with 300 particles on screen.

3.  **Easy to start, deep to master:** one-button combos, cancels, parries and element reactions.

4.  **Play anywhere, with anyone:** phone or PC, solo, couch or online.

### 4.3 Core loop

- **Seconds:** move, aim, attack or cast, dash through danger, trigger reactions.

- **Minutes (one match or run, 2 to 15 min):** clear rooms or win rounds; earn XP and unlocks.

- **Days:** unlock weapons, spells, cosmetics and mastery titles; refine loadouts.

### 4.4 Combat rules

- World scale: 1 unit = 1 pixel at the 1920x1080 reference view.

- Fighters have 100 HP, a dash with invulnerability frames, a basic attack, a weapon skill, three spell slots and an ultimate meter.

- Spells use cooldowns, not mana. The ultimate meter (100 points) fills by dealing and taking damage, roughly once per 45 to 60 s of active fighting.

- Every attack is data: startup, active and recovery frames; hitbox shape (circle, arc, capsule or ray); damage; knockback; poise damage; hit-stop; status applied; VFX and SFX ids.

- Hurtboxes are circles. Projectiles are circles or capsules. Beams are rays.

- Cancels: recovery frames can be cancelled into a dash. A spell can cancel weapon recovery once the active frames end. Inputs are buffered for 120 ms.

- Poise: heavy hits (combo finishers, Thunder Maul hits, fully charged Starbow shots, weapon skills) stagger only when poise breaks. Poise regenerates after 1.5 s without being hit.

- Parry (sword skill): a 120 ms window reflects projectiles and stuns melee attackers for 0.6 s.

- Friendly fire is off in co-op, on in free-for-all, and off between teammates in team modes.

- Hit-stop freezes the whole game only in single-player. With two or more players, local or online, only the attacker and the victim freeze, so nobody else's game pauses.

### 4.5 Status effects

| Status   | Source                  | Effect                                                            | Duration              | Visual cue                    |
|----------|-------------------------|-------------------------------------------------------------------|-----------------------|-------------------------------|
| Burning  | Fire                    | 4 damage per second; spreads to oil and grass                     | 3 s, refreshes        | Orange flicker, rising embers |
| Chilled  | Frost                   | Move and attack speed -30%; 3 stacks become Frozen                | 4 s                   | Blue tint, frost mist         |
| Frozen   | 3 Chilled stacks        | Cannot act; a heavy physical hit shatters the ice for +50% damage | 1.2 s                 | Cracked ice shell             |
| Shocked  | Storm                   | 0.25 s micro-stun; arcs to nearby Wet targets                     | Instant               | White-violet arcs             |
| Wet      | Tide, rain, water       | Removes Burning; amplifies Storm                                  | 5 s                   | Darker tint, drips            |
| Oiled    | Oil puddles and barrels | Fire on it explodes                                               | 6 s                   | Dark glossy sheen             |
| Rooted   | Nature                  | Cannot move; can still attack and cast                            | 1 s                   | Vines at the feet             |
| Shielded | Arcane                  | Absorbs damage                                                    | Until broken, max 4 s | Hexagon bubble                |

### 4.6 Element reactions

| Trigger                         | Reaction       | Result                                                                         |
|---------------------------------|----------------|--------------------------------------------------------------------------------|
| Fire hits Oiled                 | Ignition blast | 40 damage in radius 90, knockback, applies Burning                             |
| Storm hits Wet                  | Conduction     | x1.5 damage; chains to every Wet target within 160 units                       |
| Fire hits Frozen or an ice wall | Steam burst    | Removes Frozen; a steam cloud blocks vision for 3 s and burns for 2 per second |
| Heavy physical hit on Frozen    | Shatter        | +50% damage; ice shards hit nearby enemies for 10                              |
| Tide hits Burning               | Douse          | Removes Burning, applies Wet                                                   |
| Frost hits Wet                  | Flash freeze   | Instantly Frozen                                                               |
| Storm hits Oiled                | Spark          | Applies Burning, no explosion                                                  |
| Fire hits Nature zones or vines | Wildfire       | Fire spreads along the vines and grass                                         |

Every reaction must be readable: a unique sound sting, a one-word localized popup ("SHATTER!") and a distinct VFX burst.

## 5. Content: weapons, spells, ultimates, loadouts

Ship 6 weapons, 14 spells and 4 ultimates. A loadout is 1 weapon + 3 spells + 1 ultimate. All numbers are starting values in data files, tuned through playtests and bot matches.

### 5.1 Weapons

| Weapon                | Basic attack                                      | Weapon skill                                                   | Identity           |
|-----------------------|---------------------------------------------------|----------------------------------------------------------------|--------------------|
| Runeblade (sword)     | 3-hit combo, 110-degree arcs, 14 / 14 / 24 damage | Parry: 120 ms window, reflects projectiles                     | All-rounder        |
| Glaive (spear)        | Long thrust, 1.6x sword range, 18 damage          | Sweep: 360-degree knockback ring                               | Spacing and zoning |
| Twin Fangs (daggers)  | Fast 4-hit combo, 8 damage each; x2 from behind   | Shadowstep: teleport behind the nearest enemy within 260 units | Assassin           |
| Thunder Maul (hammer) | Slow 2-hit combo, 30 / 40 damage, breaks poise    | Ground slam: shockwave and 0.5 s stun                          | Heavy bruiser      |
| Starbow (bow)         | Hold to charge; a full charge pierces             | Volley: 5-arrow fan                                            | Ranged damage      |
| Arcane Staff (staff)  | Rapid magic bolts, 7 damage each                  | Mana burst: push-back nova                                     | Pure caster        |

### 5.2 Spells

| Spell           | Element | Cast                          | Effect                                            | Cooldown |
|-----------------|---------|-------------------------------|---------------------------------------------------|----------|
| Fireball        | Fire    | Aimed projectile              | 22 damage, explodes in radius 70, applies Burning | 5 s      |
| Flame Wave      | Fire    | 60-degree cone                | 18 damage, Burning, push                          | 8 s      |
| Ice Shards      | Frost   | 3-shard spread                | 10 damage each, Chilled                           | 4 s      |
| Frost Nova      | Frost   | Ring around the caster        | 12 damage, 2 Chilled stacks                       | 10 s     |
| Ice Wall        | Frost   | Place a 220 x 30 wall         | Blocks movement and projectiles for 4 s           | 12 s     |
| Chain Lightning | Storm   | Target within 400 units       | 16 damage, chains to 4 targets, Shocked           | 7 s      |
| Blink           | Storm   | Teleport 220 units            | 0.15 s invulnerable                               | 6 s      |
| Thunderstrike   | Storm   | AoE at the cursor after 0.6 s | 35 damage, Shocked                                | 9 s      |
| Tidal Wave      | Tide    | Wide line                     | 10 damage, Wet, strong knockback                  | 9 s      |
| Healing Spring  | Tide    | Zone, radius 120, 4 s         | Heals allies 6 per second, removes Burning        | 16 s     |
| Vine Snare      | Nature  | Projectile                    | 8 damage, Rooted                                  | 8 s      |
| Thornfield      | Nature  | Zone, radius 140, 5 s         | Slows 25%, 5 damage per second, can burn          | 12 s     |
| Arcane Shield   | Arcane  | Self or ally                  | Absorbs 40 damage for 4 s                         | 12 s     |
| Gravity Well    | Arcane  | Zone at the cursor, 1.5 s     | Pulls enemies inward, then 15 damage              | 14 s     |

### 5.3 Ultimates

| Ultimate      | Element  | Effect                                                                                           |
|---------------|----------|--------------------------------------------------------------------------------------------------|
| Meteor Storm  | Fire     | 6 meteors over 3 s around the cursor; 30 damage each; Burning                                    |
| Blizzard      | Frost    | Storm zone, radius 300, for 5 s; applies Chilled every 0.5 s                                     |
| Thunder Dome  | Storm    | Dome, radius 260, for 4 s; zaps every enemy inside twice per second; enemies inside cannot leave |
| Blade Tempest | Physical | 8 blades orbit the caster for 5 s; 12 damage per hit; +30% move speed                            |

### 5.4 Starter presets

Presets let new players jump straight in; each one shows off a reaction combo.

| Preset      | Weapon       | Spells                                 | Ultimate      | Signature combo                                                 |
|-------------|--------------|----------------------------------------|---------------|-----------------------------------------------------------------|
| Spellblade  | Runeblade    | Ice Shards, Blink, Frost Nova          | Blade Tempest | Frost Nova plus one shard freezes; the third sword hit shatters |
| Pyromancer  | Arcane Staff | Fireball, Flame Wave, Arcane Shield    | Meteor Storm  | Ignite oil barrels near groups                                  |
| Stormcaller | Starbow      | Chain Lightning, Tidal Wave, Blink     | Thunder Dome  | Soak a group, then conduct lightning through it                 |
| Warden      | Thunder Maul | Ice Wall, Ice Shards, Healing Spring   | Blizzard      | Wall off, chill, then slam to shatter                           |
| Shade       | Twin Fangs   | Vine Snare, Blink, Gravity Well        | Blade Tempest | Root, step behind, backstab                                     |
| Druid       | Glaive       | Thornfield, Tidal Wave, Healing Spring | Thunder Dome  | Hold zones and push enemies into thorns                         |

## 6. Modes, arenas, enemies and progression

Six modes share one simulation. Four work fully offline, two are online, and bots can fill any empty slot.

### 6.1 Modes

| Mode                  | Players                      | Offline                     | Description                                                                                                                                                               |
|-----------------------|------------------------------|-----------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Gauntlet (roguelite)  | 1-4 co-op                    | Yes                         | 3 biomes (Ember Forge, Stormspire, Frost Hollow) x 4 rooms, each ending with its boss. After each room, pick 1 of 3 boons. Heat levels 0-10 add enemy affixes for replay. |
| Versus                | 2-4: duel, 2v2, free-for-all | Yes, local players and bots | Rounds, first to 3 wins. Arena and modifier selection.                                                                                                                    |
| Training              | 1                            | Yes                         | Configurable dummies, damage-per-second meter, hitbox and frame-data overlays.                                                                                            |
| Tutorial              | 1                            | Yes                         | A 2-minute interactive lesson on first launch: move, attack, dash, cast, trigger a reaction.                                                                              |
| Online Co-op Gauntlet | 2-4                          | No                          | Gauntlet over peer-to-peer.                                                                                                                                               |
| Online Versus         | 2-4                          | No                          | Private rooms by code, link or QR code. Public lobby browser is a stretch goal.                                                                                           |

Boons: write 36 in data, for example "Fireball splits into 3 on impact", "Dash leaves a frost trail", "Chain Lightning jumps 2 more times", "Parry releases a shockwave", "+20% damage to Burning enemies", "Kills restore 3 HP".

Daily Trial: a seeded Gauntlet run that changes every calendar day. The seed is the date, so it works offline.

### 6.2 Arenas

| Arena         | Hazards                                                                                     | Mood                                     |
|---------------|---------------------------------------------------------------------------------------------|------------------------------------------|
| Ember Forge   | Lava cracks (Burning zones), oil barrels that explode, braziers that light the room         | Black iron, orange glow, rising embers   |
| Stormspire    | Rain makes everyone Wet every 20 s; lightning rods strike every 8 s; gusts bend projectiles | Slate blue, violet flashes, rain streaks |
| Frost Hollow  | Ice floor with low friction, breakable ice pillars, freezing mist pockets                   | Deep teal, white haze, drifting snow     |
| Verdant Ruins | Tall grass hides fighters and burns; water pools apply Wet; vine walls burn away            | Moss green, golden light shafts, pollen  |

Each arena has 3 layouts, its own color grade, ambient particles, ambient sound bed and music theme, and valid spawn points for 1 to 4 players.

### 6.3 Enemies (Gauntlet)

| Enemy         | Role        | Behavior                                                                           |
|---------------|-------------|------------------------------------------------------------------------------------|
| Husk          | Melee grunt | Chases; telegraphed lunge                                                          |
| Slinger       | Ranged      | Keeps 300-400 units away; leads its shots                                          |
| Bulwark       | Tank        | Shield blocks frontal damage; flank it or break it with heavy hits                 |
| Hexer         | Caster      | Telegraphed ground AoE; retreats when approached                                   |
| Sparkling     | Swarm       | Packs of 6-10; explodes on contact after a 0.5 s telegraph                         |
| Wraith        | Ambusher    | Invisible until it attacks; blinks away afterwards                                 |
| Elite affixes | Modifier    | Burning, Frosted, Shielded, Hasted or Splitting; stack on any enemy at higher Heat |

### 6.4 Bosses

- **Cinderhulk** (Ember Forge): slam shockwaves, lava pools; phase 3 adds meteor rain.

- **Tempest Matriarch** (Stormspire): lightning lattice patterns, wind pushes, chain storms that punish Wet players.

- **The Hollow King** (Frost Hollow): ice clones, freezing beams, a blizzard that shrinks the arena.

- **Verdant Ruins boss:** stretch goal.

Every boss has an intro title card, 3 phases shown on its health bar, readable patterns with 0.6 to 1.2 s telegraphs, stagger windows, and its own music layer.

### 6.5 AI

- Enemies use state machines plus steering (seek, flee, arrive, separation). Pathfinding is A\* on a coarse grid; swarms use a flow field.

- Attack tokens limit how many enemies attack one player at once (2 or 3), so fights stay fair.

- PvP bots come in Easy, Normal, Hard and Nightmare. They predict aim with difficulty-based error, dodge telegraphed attacks, use combos and reactions, kite when ranged and retreat when low.

- Bot reaction times never go below 180, 150, 120 and 90 ms per difficulty.

- Bots also play the attract-mode match behind the main menu.

### 6.6 Progression

- Account levels 1 to 50 from XP. Each level unlocks a weapon, spell, ultimate, cosmetic or title; everything is reachable through play.

- Weapon mastery tracks (levels 1 to 10) with cosmetic rewards. 40 achievements.

- Cosmetics: 3 body shapes, color palettes, 10 headwear pieces, 6 capes, weapon glow tints and victory poses.

- No purchasable currency, no loot boxes, no ads.

- Saves are local, versioned and migrated on load. Players can export and import a save file or code.

## 7. Art direction: Luminous Arcana

All art is drawn in code: dark, low-saturation worlds, saturated glowing magic, strong silhouettes and dynamic light. Vector shapes are baked into texture atlases at load, so the game stays fast and tiny.

### 7.1 Camera and framing

- Every device sees the same gameplay area, about 1920x1080 world units in landscape. Extra screen width shows decorative border, never extra tactical space, so PvP stays fair.

- In portrait, show a "rotate your device" screen with an animated icon.

### 7.2 Color language

| Element                   | Core     | Glow     | Rule                      |
|---------------------------|----------|----------|---------------------------|
| Fire                      | \#FF6A2B | \#FFD166 | Warm and flickering       |
| Frost                     | \#7FDBFF | \#E8FCFF | Hard edges, crystalline   |
| Storm                     | \#B388FF | \#FFFFFF | Jagged, strobing          |
| Tide                      | \#3A7BFF | \#9EC5FF | Flowing, round shapes     |
| Nature                    | \#6BE06B | \#D7FF8A | Organic, growing lines    |
| Arcane                    | \#FF4FD8 | \#FFC2F2 | Geometric, hexagons       |
| Physical                  | \#F2F2F2 | \#FFE3A3 | Warm white sparks         |
| Danger (enemy telegraphs) | \#FF3B3B | 35% fill | Reserved for threats only |

Team identity uses a ring under the fighter, an outline and a nameplate icon shape (circle, triangle, square, diamond), never spell colors. Colorblind modes remap these colors (section 13).

### 7.3 Characters

- Fighters are rigs of layered vector parts: shadow, legs, torso, cape, arms, head, headwear and weapon, baked to textures per cosmetic combination.

- Procedural animation: walk bob, lean into velocity, squash and stretch on dash start and end, anticipation and follow-through on attacks, recoil on hit, idle breathing.

- Capes hang on a 6-point verlet chain and react to movement and wind.

- 8-direction facing: flip the body and rotate arms and weapon toward the aim.

- Defeat: a dissolve shader with a glowing edge, then soul wisps rise. No gore.

### 7.4 World

- Floors are procedural (noise-based stone, ice, moss and metal) and baked into chunk textures.

- Walls get rim light on their top edges. Props include barrels, braziers, pillars, crystals and ruins.

- A decal layer holds scorch marks, frost patches and cracks: at most 64, the oldest fade out.

### 7.5 Light and composition

- Light map: a render texture filled with the arena's ambient color plus additive radial lights from spells, projectiles, braziers and explosions, multiplied over the world. Lights can flicker. The Low tier uses a baked vignette only.

- Soft ellipse shadows under every actor; projectiles cast a faint glow on the floor.

- Draw order: floor, decals, shadows, actors and props (y-sorted), projectiles, additive particles, light map, post FX, HUD.

### 7.6 UI look and assets

- Dark translucent panels, thin gold rune borders, generous spacing.

- Fonts, all self-hosted under OFL: Rubik for UI (Latin and Hebrew), Cinzel for Latin titles, Frank Ruhl Libre for Hebrew titles.

- The app icon, splash screen and favicon are generated from the same rune sigil code at build time.

- Override system: public/overrides/manifest.json maps any asset id (sprite, atlas, sound, music track) to a file. A listed file replaces the generated version; nothing else changes.

## 8. VFX bible

Feedback stacks on every impact: hit-stop, flash, particles, light, camera and sound all start in the same frame. Build these as reusable, data-driven effects, each triggered by simulation events.

### 8.1 Effects

| Effect            | Specification                                                                                                                                                                                                                    |
|-------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Hit-stop          | Light 50 ms, heavy 90 ms, kill 140 ms, reaction 110 ms; ease back in over 40 ms                                                                                                                                                  |
| Screen shake      | Trauma model: trauma 0-1, offset = max offset x trauma squared, Perlin-noise driven, rotation up to 1.5 degrees, decay 1.6 per second; scaled by the accessibility slider; reduced in local multiplayer                          |
| Camera            | Critically damped follow, 12% look-ahead toward the aim, +4% zoom punch on heavy hits, multi-target framing for local multiplayer, 0.25x slow-motion for 0.6 s on the last kill of a round                                       |
| Hit flash         | Victim renders pure white for 2 frames, then tints toward the element color for 3 frames                                                                                                                                         |
| Particles         | Pooled particles (pool sized to the tier budget, up to 6,000) in ParticleContainers; scale, alpha and color curves over life; drag, gravity and spin; additive or normal blend; burst, continuous, trail and along-path emitters |
| Weapon trails     | Mesh swing smears: an arc ribbon of 6-10 segments with gradient alpha, sampled from the weapon tip every frame                                                                                                                   |
| Projectile trails | Rope-mesh ribbons plus sparse sparks; bright core sprite and soft halo                                                                                                                                                           |
| Dash              | 3-4 afterimages fading over 150 ms; dust puffs at start and end                                                                                                                                                                  |
| Lightning         | Midpoint-displacement bolts with 1-3 branches, regenerated every 33 ms; bright core line plus wide glow line; light flash at both ends; scorch decal                                                                             |
| Explosions        | 1-frame white flash disc, expanding fireball with noise dissolve, smoke puffs (normal blend), velocity-stretched sparks, debris chips, shockwave ring with distortion, light pulse, scorch decal, shake                          |
| Frost             | Hard-edged crystal shards, frost mist, cracked ice shell on Frozen targets, shatter into 12-20 shards                                                                                                                            |
| Fire              | Noise-animated flames, rising embers, heat-haze distortion on High and Ultra                                                                                                                                                     |
| Water             | Splash crowns, ripple rings, droplets; Wet targets drip                                                                                                                                                                          |
| Nature            | Vines grow with a line-draw animation; leaves and pollen                                                                                                                                                                         |
| Arcane            | Hexagon shield cells that crack when hit; gravity-well swirl with inward streaks                                                                                                                                                 |
| Telegraphs        | Enemy AoE shapes fill from center to edge during the wind-up and flash for the last 100 ms; danger color only                                                                                                                    |
| Damage numbers    | Bitmap text; pop from 1.4x to 1.0x over 120 ms, then rise and fade; crits larger with an outline; hits within 200 ms on one target merge                                                                                         |
| Reaction popups   | One word ("SHATTER!") with a radial burst in the reaction's color                                                                                                                                                                |
| Spawn and blink   | Rune circle draws in over 300 ms; blink leaves a fading silhouette at the origin and a burst at the destination                                                                                                                  |
| Defeat            | Dissolve shader with a glowing edge, then rising soul wisps                                                                                                                                                                      |
| Post FX           | Bloom on the emissive layer, vignette, per-arena color grade, chromatic aberration pulse (max 2 px) on heavy hits, shockwave distortion, red edge vignette and slight desaturation at low HP                                     |
| UI juice          | Radial cooldown wipes with a shine when ready, buttons scale to 0.94 on press, HP bar with a delayed white damage trail, pulsing combo counter                                                                                   |

### 8.2 Quality tiers

| Tier   | Resolution scale         | Particle budget | Post FX                                           |
|--------|--------------------------|-----------------|---------------------------------------------------|
| Low    | 0.75, pixel ratio cap 1  | 25%             | None; baked vignette                              |
| Medium | 1.0, pixel ratio cap 1.5 | 50%             | Half-resolution bloom, vignette                   |
| High   | 1.0, pixel ratio cap 2   | 100%            | Adds color grade, chromatic aberration, shockwave |
| Ultra  | 1.0, pixel ratio cap 2   | 150%            | Adds heat haze and extra lights                   |

- Auto mode starts at Medium on phones and High on desktop. If average frame time stays above 18 ms for 2 s, it lowers resolution scale first, then the tier.

- "Reduce flashes" clamps flash opacity to 30% and disables chromatic aberration pulses and full-screen flashes.

- Post FX run once on the whole world layer, never on many small containers.

## 9. Audio bible

All sound is synthesized. Recipes render into AudioBuffers during loading, and a small mixer plays them with variation, stereo position and priority.

### 9.1 Engine

- One AudioContext, resumed on the first user gesture, as mobile browsers require. Suspend it when the page is hidden; resume on return.

- Buses: SFX, UI, Ambience and Music feed a master compressor set as a limiter. Each bus has a saved volume slider.

- Ducking: big impacts, boss intros and reaction stings lower Music by 6 dB for 300 ms.

- Rendering: each recipe renders 3-5 variants with OfflineAudioContext during loading, in small batches across frames so the loading screen never stalls.

- Variation: random variant (never the same one twice in a row), pitch +/-6%, gain +/-2 dB.

- Voices: at most 4 instances per sound and 32 in total; the oldest, lowest-priority voice is stolen.

- Space: stereo pan from screen position, attenuation by distance from the camera center, -6 dB off-screen, low-pass filter inside steam clouds and in the pause menu.

- Layering rule: every impact has a transient (click or crack, 5-20 ms), a body (thump, crunch or zap, 60-200 ms) and a tail (sizzle, ring or debris, 200-800 ms).

- Material-aware hits: cloth and leather, armor (metallic ring), ice (glassy), stone (gritty).

- Mix targets: render recipes to a -3 dBFS peak; impacts sit 3 dB above swings; UI sits 9 dB below SFX.

- ZzFX may be used for quick prototypes. Final recipes use the own synth, with layers and filters. Appendix B gives starting recipes.

### 9.2 Sound list

| Group     | Sounds                                                                                                                                  |
|-----------|-----------------------------------------------------------------------------------------------------------------------------------------|
| UI        | Hover, click, back, confirm, error, toggle, slider tick, unlock, level up, achievement, countdown 3-2-1-go, victory sting, defeat sting |
| Movement  | Footsteps on stone, grass, ice, metal and water; dash whoosh; dash landing; blink out; blink in                                         |
| Weapons   | Per weapon: light swing, heavy swing, skill. Impacts per material. Parry ring, bow draw and release, staff bolt                         |
| Spells    | Per spell: cast, travel loop where needed, impact                                                                                       |
| Statuses  | Ignite, burning loop, chill, freeze, shatter, shock zap, splash, root snap, shield up, shield crack                                     |
| Reactions | Ignition blast, conduction, steam burst, shatter, douse, flash freeze, spark, wildfire                                                  |
| Enemies   | Spawn, telegraph, attack, hurt and defeat for each type                                                                                 |
| Bosses    | Synth roar intro, phase change, signature attacks                                                                                       |
| World     | Lava bubbling, rain, thunder, wind, cave drips, insects and birds, brazier crackle                                                      |
| Rewards   | Boon offer, boon pick, XP tick, unlock fanfare                                                                                          |

### 9.3 Music

- A generative sequencer written in code. Each arena has a theme in its own mode: Ember Forge in D Phrygian, Stormspire in E minor, Frost Hollow in A Dorian, Verdant Ruins in G Lydian, at 90-140 BPM.

- Four stems per theme: pad, bass, percussion, and lead or arpeggio. Combat intensity (0-3) fades stems in and out on bar boundaries.

- Extra pieces: menu theme, boss layer (one more stem and a faster tempo), victory and defeat stingers.

- Voices: detuned saw pads with slow filter movement, FM bells, noise percussion, plucked arpeggios (Karplus-Strong). Reverb uses a convolution impulse generated in code.

- Any music file listed in the override manifest replaces its generated track.

### 9.4 Haptics

- Browsers: feature-detect navigator.vibrate and skip silently where it is missing, for example on iOS. Patterns: hit taken 30 ms, heavy hit dealt 15 ms, shatter 20-40-20 ms.

- Capacitor builds: use the official @capacitor/haptics plugin on Android and iOS.

- Gamepads: dual-rumble through vibrationActuator where supported.

- Settings: a haptics toggle and a strength slider.

## 10. Controls and input

Every device produces the same InputFrame each tick. Gameplay, bots, replays and netcode never care where an input came from.

interface InputFrame {  
tick: number; // simulation tick  
moveX: number; // int8, -127..127  
moveY: number; // int8, -127..127  
aim: number; // uint16 angle, 0..65535  
buttons: number; // uint16 bitmask: attack, skill, dash, spell1-3, ultimate, interact, emote  
}  
// Network form: 6 bytes plus the tick number.

### 10.1 Keyboard and mouse

| Action                | Default                                                    |
|-----------------------|------------------------------------------------------------|
| Move                  | WASD (arrow keys for a second player on a shared keyboard) |
| Aim                   | Mouse                                                      |
| Basic attack          | Left mouse button                                          |
| Weapon skill          | Right mouse button                                         |
| Dash                  | Space                                                      |
| Spells 1-3            | Q, E, R                                                    |
| Ultimate              | F                                                          |
| Quick chat and emotes | T                                                          |
| Scoreboard            | Tab                                                        |
| Pause                 | Esc                                                        |

### 10.2 Gamepad

- Left stick moves. Right stick aims, with an adjustable aim-assist cone (0-100%).

- RT attack, LT weapon skill, A (Cross) dash, X / Y / B (Square / Triangle / Circle) spells, RB ultimate, D-pad quick chat, Start pause.

- Use the Standard Gamepad mapping. Show generic glyphs, or platform glyphs when the gamepad id makes the brand clear.

### 10.3 Touch (phones and tablets, landscape)

- Left half: a floating joystick appears where the thumb lands (15% dead zone, 64 CSS px radius) and fades on release.

- Right side: a large Attack button (88 px). Tap attacks with smart auto-aim (nearest enemy within a 70-degree cone of the movement direction); drag aims manually.

- Three spell buttons sit in an arc around Attack. Drag to aim with a ground indicator and a cancel zone; tap to quick-cast with auto-aim.

- A Dash button dashes in the movement direction. The Ultimate button sits above the arc with a fill ring.

- Options: auto-attack, aim-assist strength, button size (80-130%), left-handed mirror, opacity, and a drag-and-drop layout editor.

- Multi-touch: track every pointer id, so a second finger never steals the joystick.

- Browser defenses: touch-action: none; block pull-to-refresh, double-tap zoom, long-press menus and text selection. On Android, request fullscreen and a landscape lock when a match starts.

### 10.4 Input UX

- Detect the last-used device and switch button prompts, glyphs and HUD layout instantly.

- Full rebinding for keyboard and gamepad, with conflict highlighting.

- Local multiplayer join screen: "Press any button to join", one slot per device.

## 11. Multiplayer: peer-to-peer, host-authoritative

The room creator's device runs the authoritative simulation. Up to 3 other players connect to it directly over WebRTC, with no game server.

### 11.1 Transport

- Signaling and discovery: Trystero with its default public relays. Make the strategy switchable in settings (for example Nostr, MQTT or BitTorrent) in case a network blocks one.

- Use a unique appId, and put the build version in the room name so different versions never meet.

- Two logical channels: reliable and ordered for lobby, chat and match events; unreliable and unordered for inputs and snapshots.

- If the installed Trystero exposes the underlying RTCPeerConnection, open an extra negotiated data channel with the same settings on both ends: { negotiated: true, id: 7, ordered: false, maxRetransmits: 0 }. Otherwise send through Trystero actions and rely on input redundancy. Record the choice in docs/DECISIONS.md.

- ICE: public STUN servers, for example stun.cloudflare.com (free and unlimited) and Google's public STUN.

- TURN is optional: a settings field for a TURN URL and credentials, empty by default. Document [Cloudflare Realtime TURN](https://developers.cloudflare.com/realtime/turn/faq/) as a free option: 1,000 GB per month free, credentials that expire within 48 hours, minted by a tiny Cloudflare Worker. Never commit secrets.

- All networking sits behind a NetTransport interface with two implementations: LoopbackTransport (tests and a fake-online dev mode with latency, jitter and loss) and TrysteroTransport.

### 11.2 Netcode model

- Fixed simulation tick of 60 Hz on host and clients.

- Clients send their InputFrame every tick. Each packet also repeats the previous 7 inputs, so lost packets cost nothing.

- The host sends snapshots at 30 Hz: quantized positions (int16 at 1/8 unit), velocities, facing, HP, statuses, cooldowns, projectile spawns and removals, plus an event list (hits, reactions, defeats, pickups) with ids.

- Delta-compress against the last snapshot each client acknowledged. Keep packets under 1,100 bytes.

- Predict the local player's movement, dash and attack startup. Reconcile by rewinding to the snapshot tick and replaying unacknowledged inputs. Smooth corrections over 100 ms; snap when the error exceeds 64 units.

- Interpolate remote entities with an adaptive buffer: 100 ms by default, 50-200 ms based on measured jitter.

- Projectiles: spawn locally on cast with a temporary id, adopt the host's id when a snapshot confirms it, and remove mispredictions with a fizzle effect.

- Hit feedback: swing effects play instantly. Impact effects play when the host confirms, or immediately when local prediction is confident (target well inside the hitbox).

- Clock sync: ping every second; clients estimate round-trip time and keep their tick about half the round trip plus the buffer ahead.

- Host validation: clients send inputs only. The host checks cooldowns, ranges and rates, so a modified client cannot teleport or spam.

- Determinism: the same seed and inputs always produce the same state hash. Use it in tests and as a desync detector in debug builds.

- Bandwidth target: under 30 KB/s per client with 4 players.

- Stretch goal: lag compensation, where the host rewinds other fighters by up to 150 ms when validating a client's melee hit.

### 11.3 Lobby and rooms

- Create a room and get a 5-character code from an unambiguous alphabet (no O/0 or I/1), a share link (?room=CODE) and a QR code on screen.

- Join by typing the code, opening the link or scanning the QR code.

- Lobby: players with ping bars, ready toggles, team and loadout picks. The host picks mode, arena and rounds and can remove players.

- Communication: localized quick-chat phrases and emotes only.

- On join, peers compare build versions and refuse mismatches with a clear message.

- Stretch goal: a public lobby browser. Every client also joins a well-known room (lobby-v\<version\>), where open rooms advertise themselves every 3 s.

### 11.4 Failure handling

- A client drops: a bot takes over its fighter instantly. The player can rejoin within 60 s and reclaim it.

- The host leaves: show "Host disconnected", then offer to finish the Gauntlet run offline with bots from the last snapshot, or return to the lobby in Versus. Host migration is a stretch goal.

- No connection (strict NAT): explain it in plain words, suggest the same Wi-Fi or a TURN server, and offer local play.

- Mobile app sent to the background: stop sending input; after 10 s a bot takes over.

### 11.5 Debug tools

- Network overlay: round-trip time, jitter, packet loss, snapshot size, bandwidth, prediction error.

- Dev builds can add latency, jitter, loss and duplication to any transport.

- Stretch goal: offline LAN play by exchanging the WebRTC offer and answer through QR codes between two devices on the same Wi-Fi, with no internet.

## 12. Offline, PWA and platform packaging

The web build is the product. Every other platform wraps the same dist/ folder.

### 12.1 PWA and offline

- Precache every built file (code, fonts, generated icons) with vite-plugin-pwa. Updates use a prompt: an in-game "Update ready, restart" toast, never a surprise reload mid-match.

- Manifest: name, short name, theme colors, display: fullscreen with standalone as fallback, orientation: landscape, maskable icons generated at build time.

- Install: show an in-game Install button when the browser offers installation. On iOS, show two-step "Share, then Add to Home Screen" instructions.

- Call navigator.storage.persist() so the browser keeps saves.

- Use the Screen Wake Lock API during matches, the Fullscreen API where available, and env(safe-area-inset-\*) for notches and home indicators.

- The build must work both from a sub-path (GitHub Pages) and from the root (itch.io, Capacitor, Tauri). Use relative asset URLs.

### 12.2 Packaging

| Target                | Tool                           | Command                      | Notes                                                                                                       |
|-----------------------|--------------------------------|------------------------------|-------------------------------------------------------------------------------------------------------------|
| Web                   | GitHub Actions to GitHub Pages | Deploy on every push to main | Free for public repositories                                                                                |
| itch.io               | Zip of dist/                   | npm run build:itch           | HTML5 upload                                                                                                |
| Android               | Capacitor 8                    | npm run build:android        | Debug APK for sideloading; Google Play is optional and charges a one-time developer fee                     |
| iOS                   | Capacitor 8                    | npm run build:ios            | Needs a Mac with Xcode; the App Store needs a paid Apple developer membership, so the free route is the PWA |
| Windows, macOS, Linux | Tauri 2                        | npm run build:desktop        | Installers built on free GitHub Actions runners for public repositories                                     |

Capacitor details: disable WebView pinch zoom, keep the screen on, lock landscape, use @capacitor/haptics, and map the Android back button to the pause menu.

README prerequisites: Node.js 22.12+, Git, Android Studio (Android), Xcode on macOS (iOS), and the Rust toolchain (Tauri).

## 13. UI, UX, accessibility and localization

Menus are fast, readable and thumb-friendly: any match starts within 3 taps of launch.

### 13.1 Screens

- **Loading:** animated rune sigil while art and audio generate, a progress bar and gameplay tips.

- **Main menu:** a live bot match plays behind it. Buttons: Play, Loadout, Customize, Progress, Settings, Credits.

- **Play:** Gauntlet, Versus, Online, Training, Tutorial, plus Continue Run when a run is saved.

- **Loadout:** weapon, spell and ultimate pickers with a live preview dummy and stat bars.

- **Customize:** character parts and palettes with a turning preview.

- **Online:** Create Room, Join (code, link or QR scan), Public Rooms (stretch goal).

- **Settings:** Video (tier, resolution scale, FPS cap, shake, flashes), Audio (buses), Controls (bindings, touch layout, aim assist, haptics), Accessibility, Language, Network (signaling strategy, TURN).

- **In match:** pause menu, boon choice, unlock popups, results (damage, reactions triggered, MVP).

### 13.2 HUD

- HP bar with a delayed white damage trail and status icons; ultimate meter; spell bar with radial cooldowns and the current device's glyphs.

- Boss bar with phase markers, round timer and score, kill feed in the top right, small ping indicator online.

- On phones the HUD stays out of thumb zones, and touch buttons double as cooldown displays.

### 13.3 Accessibility

- Screen shake 0-100%, Reduce Flashes, UI scale 80-150%.

- Colorblind modes (protanopia, deuteranopia, tritanopia) remap element and team colors; team shapes appear on every indicator.

- Hold-or-toggle for charged attacks, aim assist, auto-attack, and game speed 70-100% in solo modes.

- Captions for boss sounds, for example "\[roars\]".

- Full keyboard and gamepad navigation of every menu, with a visible focus ring.

### 13.4 Localization

- Every string lives in en.json and he.json; a test fails on hard-coded UI strings.

- Hebrew: set dir="rtl" on the document root, mirror menu layouts, keep numbers and key names left-to-right, and use fonts with Hebrew glyphs. The game world never mirrors.

- Switching language applies instantly, without a reload.

- Run a pseudo-localization test with long strings to catch overflow.

## 14. Engineering architecture and code rules

A pure, deterministic simulation sits at the center. Rendering, audio, input and networking only read from it or feed inputs into it.

### 14.1 Folder layout

src/  
main.ts boot, loading, app state machine  
config/ game.config.ts, quality tiers, constants  
core/ fixed-step loop, time, seeded RNG, math, pools, event bus  
sim/ PURE: world state, entities, systems (movement, combat,  
projectiles, statuses, reactions, AI, spawning, hazards)  
content/ data only: weapons, spells, ultimates, statuses, reactions,  
enemies, bosses, boons, arenas, presets, tuning  
render/ Pixi setup, layers, camera, art baking, character rig,  
particles, trails, lightning, decals, lighting, post FX  
audio/ mixer, buses, synth recipes, variation, music sequencer  
input/ keyboard, mouse, gamepad, touch, bindings, InputFrame  
net/ NetTransport, Loopback and Trystero transports, binary codec,  
snapshots, prediction, interpolation, lobby  
modes/ gauntlet, versus, training, tutorial, attract  
ui/ DOM menus, Pixi HUD, i18n, accessibility  
platform/ PWA, storage, haptics, wake lock, fullscreen, Capacitor bridges  
debug/ overlays, cheats, network simulator (dev builds only)  
tests/ Vitest unit, simulation and netcode tests  
e2e/ Playwright tests and screenshot scripts  
docs/ PLAN.md, DECISIONS.md, PROGRESS.md, ARCHITECTURE.md  
public/overrides/ optional real assets and manifest.json

### 14.2 Invariants

1.  sim/ never touches the DOM, PixiJS, Web Audio, Math.random or Date.now. It uses the seeded RNG and the tick counter, and runs in Node for tests.

2.  Fixed 60 Hz timestep with an accumulator. Rendering interpolates between the last two states. After a stall, catch up at most 5 ticks.

3.  Presentation never mutates simulation state. The simulation emits events (hit, cast, reaction, defeat); render, audio and haptics subscribe.

4.  Every tunable number lives in content/ with TypeScript types. No magic numbers in systems.

5.  No allocations per frame in hot paths: pools for entities, projectiles, particles, sound voices and temporary vectors.

6.  Broad-phase collision uses a spatial hash grid (128-unit cells); narrow-phase tests circles, arcs, capsules and rays.

7.  Entity storage is a simple ECS or struct-of-arrays. Pick one and document it in docs/ARCHITECTURE.md.

8.  Network and save data use binary codecs (DataView), each with a version byte.

9.  Handle WebGL context loss: rebuild baked textures and resume.

10. Strict TypeScript, no any outside boundary adapters, modules under 400 lines, JSDoc on public APIs.

11. Dev-only code (debug tools, cheats, simulators) is stripped from production builds.

### 14.3 Scripts

| Script                                                      | Does                                                          |
|-------------------------------------------------------------|---------------------------------------------------------------|
| npm run dev                                                 | Vite dev server, also exposed on the LAN for phone testing    |
| npm run check                                               | Typecheck, lint and unit tests; must pass before every commit |
| npm run test:e2e                                            | Playwright tests, including mobile emulation and offline      |
| npm run shots                                               | Screenshot script for visual review                           |
| npm run bench                                               | Stress scene with a frame-time report                         |
| npm run build                                               | Production web build                                          |
| npm run build:itch, build:android, build:ios, build:desktop | Platform packages                                             |

## 15. Performance budgets

Target 60 FPS on a mid-range 2021 Android phone with 4 fighters, 40 enemies and heavy spell effects on screen.

| Budget              | Target                                                                                         |
|---------------------|------------------------------------------------------------------------------------------------|
| Frame time, phone   | 16.6 ms or less: simulation 3 ms, render 9 ms, audio and UI 1.5 ms                             |
| Frame time, desktop | 6.9 ms or less at 144 Hz on a mid-range laptop                                                 |
| Draw calls          | 120 or fewer per frame, using atlases baked at load                                            |
| Live particles      | 1,000 on Low, 2,000 on Medium, 4,000 on High, 6,000 on Ultra                                   |
| Garbage collection  | No pause over 4 ms during a match; no per-frame allocations in simulation and render hot paths |
| Load time           | Main menu within 4 s on a phone over 4G on first visit; within 1.5 s when cached               |
| Download size       | 2.5 MB or less gzipped for code and fonts                                                      |
| Memory              | 300 MB or less on phones                                                                       |
| Network             | 30 KB/s or less per client; snapshots of 1,100 bytes or less                                   |
| Battery             | 60 FPS cap on phones by default; render nothing while the page is hidden                       |

Techniques:

- Bake vector art into atlases; draw particles with ParticleContainer; pool everything.

- Cap the device pixel ratio by tier, render bloom at half resolution, and scale resolution dynamically.

- Cull off-screen entities and effects.

- Apply post FX once to the world layer.

Measurement: npm run bench runs a deterministic stress scene in Playwright (Chromium) with 4x CPU throttling. It reports average and 95th-percentile frame times and fails when a budget is missed.

## 16. Testing and quality gates

Nothing is done until it passes npm run check, its own tests and a screenshot review.

### 16.1 Automated tests

- **Unit:** math, RNG, pools, codecs, damage formulas, cooldowns, invulnerability frames, poise, cancels, status timing.

- **Reactions:** one table-driven test per row of section 4.6.

- **Determinism:** two runs of 3,600 ticks with the same seed and scripted inputs produce identical state hashes.

- **Netcode:** a host and 3 clients over LoopbackTransport with 120 ms latency, 30 ms jitter and 5% loss. Assert convergence, no lost inputs, and no correction larger than 32 units after the first second.

- **Bots:** 100 headless bot-versus-bot matches finish without errors. At equal difficulty, each preset's win rate stays between 40% and 60%.

- **Saves:** every older save version migrates to the current one.

- **End-to-end (Playwright, desktop and mobile emulation with touch, landscape):** boot, menu, tutorial step, training, start a Gauntlet run, pause, settings, switch to Hebrew and check right-to-left layout, quit. No console errors or warnings.

- **Offline:** load, go offline, reload, play a solo match.

- **Online:** two browser contexts join one room (over Trystero, or a loopback stub in CI), play 30 s, and see the same score.

### 16.2 Visual review loop

- npm run shots captures key screens and effect moments at phone and desktop sizes. A dev-only hook freezes time at exact offsets, for example an explosion at 0.05 s, 0.15 s and 0.4 s.

- After every visual change, open the screenshots and judge them like an art director: silhouette clarity, contrast against the floor, color harmony, UI readable at phone size, no clutter.

- Fix and re-shoot until the screenshots look like a shipped game.

### 16.3 Manual checks

At the end of each phase, tell me exactly how to test on a real phone (the LAN dev URL), on desktop with mouse and keyboard, and with a gamepad.

## 17. Delivery phases

Build in 11 phases, Phase 0 to Phase 10. Each ends with a playable build, green checks, a commit and a short report to me. The MVP, a complete and polished solo game, is the end of Phase 5.

- **Phase 0: Foundations.**

  - Scope: repo, tooling, CLAUDE.md, docs, fixed-step loop, PixiJS boot, input to InputFrame, debug overlay, CI and GitHub Pages deploy.

  - Done when: a glowing placeholder fighter moves with keyboard, gamepad and touch joystick at 60 FPS; npm run check passes; the deployed page loads.

- **Phase 1: One perfect hit.**

  - Scope: Runeblade combo, dash, training dummy, hitboxes, hit-stop, shake, flash, sparks, 6 layered sounds.

  - Done when: hitting the dummy feels punchy within 10 seconds of play, and the screenshots pass review.

- **Phase 2: Spells and reactions.**

  - Scope: projectile system, statuses, all reactions, Arcane Staff, 6 spells (Fireball, Ice Shards, Frost Nova, Chain Lightning, Blink, Tidal Wave), Blade Tempest.

  - Done when: every reaction can be triggered in Training and is covered by a test.

- **Phase 3: Enemies and the first biome.**

  - Scope: 5 enemy types, AI, wave director, boons, Ember Forge arena, Cinderhulk boss.

  - Done when: a full biome run is fun and takes 10 to 15 minutes.

- **Phase 4: Art and audio pass.**

  - Scope: character rig and procedural animation, lighting, decals, post FX, quality tiers, all MVP sounds, generative music v1.

  - Done when: screenshots look like a shipped indie game and the bench passes on Medium.

- **Phase 5: Menus, progression, saves, languages (MVP).**

  - Scope: all screens, settings, accessibility, English and Hebrew with right-to-left, tutorial, unlocks, achievements.

  - Done when: a new player goes from first launch to a finished run without help, in either language.

- **Phase 6: Local multiplayer and bots.**

  - Scope: device assignment, shared camera, Versus modes, bot difficulties.

  - Done when: 4 local players (keyboard plus 3 gamepads) finish a Versus match, and the bot tests pass.

- **Phase 7: Online multiplayer.**

  - Scope: transport, lobby, codes, links and QR, host-authoritative netcode, prediction, interpolation, failure handling, network debug tools.

  - Done when: a phone and a PC on different networks finish a smooth 2v2 match, also with 120 ms of simulated latency.

- **Phase 8: Mobile and offline polish.**

  - Scope: touch layout editor, haptics, safe areas, wake lock, PWA install and update flow, low-end tuning.

  - Done when: the offline test passes and a real mid-range phone holds 60 FPS on Medium.

- **Phase 9: Full content.**

  - Scope: remaining weapons, spells and ultimates, 3 more arenas, 2 more bosses, 36 boons, cosmetics, achievements, balance pass.

  - Done when: everything in sections 5 and 6 is in, tested and tuned.

- **Phase 10: Ship.**

  - Scope: Android build, iOS project, desktop builds, itch.io zip, README, credits, licenses, store-ready icons and screenshots.

  - Done when: every item in section 19 is checked.

## 18. Working agreement

Work like a senior engineer who owns the outcome: plan first, build in small verified steps, and report to me at phase boundaries.

1.  Read this whole spec first. Then write docs/PLAN.md (architecture, module list, risks, tasks per phase) and a short CLAUDE.md (commands, the invariants from section 14, coding conventions; under 150 lines).

2.  Ask me at most 5 questions, and only if they truly block you. Otherwise choose sensibly and record the decision, the options and the reason in docs/DECISIONS.md.

3.  Work phase by phase, in order. Keep the build green: run npm run check after each meaningful change and before every commit.

4.  Use git from the first minute. Commit after each finished task with a clear message. Never commit secrets: use .env.local and keep an .env.example.

5.  Keep docs/PROGRESS.md current (done, in progress, next, known issues) so a new session can resume from it. Update it before the conversation gets long.

6.  Check visuals yourself: run the screenshot script, open the images and iterate until they meet the bar. Never claim something looks good without looking at it.

7.  Never fake progress: no stubbed core features, no silent TODOs, no tests that skip the real behavior. If something is too big, say so and propose a smaller version.

8.  Before adding a dependency, check its license, size and maintenance. Prefer writing small things yourself.

9.  When unsure about a library API, read its installed type definitions or docs. Never invent an API.

10. At the end of each phase, stop and report in under 15 lines: what's new, how to test it on PC and on a phone, what's left, and risks. Wait for me to write "next" before starting the next phase.

## 19. Final definition of done

The game ships when every box below is checked on a real phone and a real computer.

- [ ] 60 FPS on a mid-range phone at Medium, and the display's refresh rate on desktop at High.

- [ ] Every player action has visual and audio feedback, plus haptics where supported.

- [ ] Offline after the first load: solo Gauntlet, Versus against bots, Training, Tutorial and local multiplayer.

- [ ] Online: 2 to 4 players across phones and PCs finish matches; dropped players and a lost host are handled cleanly.

- [ ] All content from sections 5 and 6 is implemented, data-driven and balanced by the bot tests.

- [ ] English and Hebrew are complete, right-to-left menus are correct, and no UI string is hard-coded.

- [ ] Every accessibility option from section 13 works and persists.

- [ ] Zero console errors; npm run check, end-to-end, offline and bench tests pass in CI.

- [ ] Installable PWA, Android build, desktop builds and itch.io zip exist, and the README explains how to build each.

- [ ] No paid services, tracking or ads; THIRD_PARTY_LICENSES.md and CREDITS.md are complete.

- [ ] No placeholder art, text or sound anywhere.

## Appendix A: Default tuning values

Start from these numbers and tune them in playtests. They all live in content/tuning.ts.

| Parameter                              | Starting value                                                          |
|----------------------------------------|-------------------------------------------------------------------------|
| World scale                            | 1 unit = 1 px at the 1920x1080 reference view                           |
| Simulation tick                        | 60 Hz                                                                   |
| Fighter collision radius               | 22 units                                                                |
| Move speed                             | 260 units/s; acceleration 2,400 units/s²; friction 2,000 units/s²       |
| Ice floor friction                     | 25% of normal                                                           |
| Dash                                   | 170 units in 0.16 s; invulnerable for the first 0.12 s; 0.9 s cooldown  |
| Input buffer                           | 120 ms                                                                  |
| Base HP                                | 100                                                                     |
| Knockback                              | Light 140 units/s, heavy 420 units/s, decaying at 1,800 units/s²        |
| Poise                                  | 30; regenerates after 1.5 s without hits                                |
| Hit-stop                               | 50 / 90 / 140 ms (light / heavy / kill); 110 ms for reactions           |
| Shake trauma                           | Light hit 0.15, heavy hit 0.35, explosion 0.5, boss slam 0.7            |
| Projectile speed                       | 650-900 units/s; Fireball 700                                           |
| Ultimate meter                         | Full at 100; +1 per 10 damage dealt, +1 per 12 damage taken             |
| Aim assist                             | 12-degree cone on gamepad; 70-degree smart-target cone for touch taps   |
| Camera look-ahead                      | 12% of the distance toward the aim point                                |
| Co-op revive                           | Stand next to a downed ally for 2 s; downed players drop out after 15 s |
| Versus round                           | 90 s, then a shrinking sudden-death ring                                |
| Snapshot rate and interpolation buffer | 30 Hz; 100 ms                                                           |

## Appendix B: SFX synthesis recipes

Each recipe is a function that renders its layers into an AudioBuffer. These are starting designs; refine them by ear.

| Sound            | Transient                             | Body                                                   | Tail                            | Notes                         |
|------------------|---------------------------------------|--------------------------------------------------------|---------------------------------|-------------------------------|
| Sword swing      | None                                  | Band-passed noise sweeping 2 to 5 kHz, 120 ms          | Short airy noise                | Pitch +8% per combo step      |
| Sword hit, cloth | 8 ms click                            | 90 Hz sine thump plus noise crunch, 150 ms             | Faint high ring, 250 ms         | Randomize the crunch filter   |
| Sword hit, armor | Metallic click                        | Inharmonic FM ring (ratio 1.41), 300 ms                | Noise scrape                    | Ring pitch varies per variant |
| Hammer slam      | Low click                             | Sine dropping 55 to 35 Hz plus distorted noise, 300 ms | Rumble and debris ticks, 600 ms | Ducks the music               |
| Bow release      | String pluck (Karplus-Strong, 180 Hz) | Air whoosh                                             | None                            | Draw sound rises with charge  |
| Fireball cast    | Noise burst                           | Low-pass sweep 300 Hz to 3 kHz                         | Crackle from random impulses    | Travel loop: filtered noise   |
| Fireball impact  | Bright crack                          | Noise burst plus 70 Hz thump                           | Crackle, 700 ms                 | Bigger on Ignition blast      |
| Ice shards       | Glass tick                            | Three resonant pings at 2 to 4 kHz                     | Shimmer                         | Each shard pitched apart      |
| Shatter          | Sharp crack                           | Many short pings plus noise                            | Tinkling tail, 900 ms           | Reaction sting                |
| Chain lightning  | High-passed noise crack               | Bit-crushed buzz with random gaps, 250 ms              | Distant thunder rumble          | One crack per chain jump      |
| Blink            | None                                  | Reverse-enveloped rising sine sweep                    | Airy pop                        | Mirrored at the destination   |
| Tidal wave       | None                                  | Low-passed noise swell, 600 ms                         | Bubbles from random sine blips  | Splash on each hit            |
| Vine snare       | Woody click                           | Creaking filtered noise                                | Leaf rustle                     | Snap when the root ends       |
| Arcane shield    | None                                  | Three-partial sine chord with slow attack              | Shimmer                         | Glassy crack when broken      |
| UI click         | 2 ms click                            | 1.2 kHz sine, 30 ms                                    | None                            | 9 dB below SFX                |
| Level up         | None                                  | Rising FM-bell arpeggio                                | Reverb tail                     | Ducks the music               |

## Sources

Versions and service terms above were checked on 14 December 2026:

- [Vite 8 announcement](https://vite.dev/blog/announcing-vite8.html): stable since March 2026, Rolldown bundler, Node 20.19+ or 22.12+.

- [PixiJS June 2026 update](https://pixijs.com/blog/june-2026): official agent skills and their install command.

- [pixi-filters on Socket](https://socket.dev/npm/package/pixi-filters): v6 for PixiJS v8 and sub-path imports.

- [Trystero README (0.27.0)](https://cdn.jsdelivr.net/npm/trystero@0.27.0/README.md): rooms, actions, roles and synced state.

- [Cloudflare Realtime TURN FAQ](https://developers.cloudflare.com/realtime/turn/faq/): free tier, free STUN, credential lifetime.

- [Capacitor 8 update guide](https://capacitorjs.com/docs/v8/updating/8-0): Node, Xcode and Android Studio requirements.

- [Tauri 2.12 release notes](https://v2.tauri.app/release/tauri/v2.12.0/).

- [vite-plugin-pwa README (1.2.0)](https://cdn.jsdelivr.net/npm/vite-plugin-pwa@1.2.0/README.md).

- [ZzFX on npm](https://npmjs.com/package/zzfx): MIT license.
