# Big update – progress

A checklist for the big update (9 parts). Every finished sub-step is committed and pushed to `main`
and ticked here, so a new session can read this file and continue exactly where work stopped.

Rules: GitHub Actions must be green before moving to the next part. Never break saved progress
(migrate DataStore data). New text in Hebrew (and English once part 6 lands).

## Part 1 – Remove Wind Blade and Water Wave
- [x] 1a. Remove both spells from the game (enum, recognizer, visuals, sounds, haptics, AI, group bots), their 6 signature combos (Electric Storm, Quicksand, Tsunami, Blade Storm, Tempest, Sky Spear) and the engine code for them; Siren now unlocks Bubble early
- [x] 1b. Save migration: drop the two spells from saved loadouts and fill the slots with other unlocked spells; drop their combos from the discovered list
- [x] 1c. Tests updated, confusion + benchmark + balance re-run, CI green (17193ce)

Notes: ids 10 and 11 are never reused (`Spell.REMOVED_IDS`); arrays indexed by id use `Spell.ID_SLOTS`.
Saves are versioned: `ProfileRepository.SAVE_VERSION` / `migrate()` (version 2 = this part).
Recognizer after removal: easy 96.9% ok / 0.27% wrong, normal 95.5% / 0.15%, precise 91.0% / 0.08%.

## Part 2 – Magic Shop (spell upgrades)
- [x] 2a. Data: "נקודות קסם" balance (earned with XP, starting balance from total XP), upgrade levels per spell, daily free reset; DataStore migration
- [x] 2b. Rules: 5 levels per spell, a fitting bonus per spell, rising cost, cap ~+28%, combos get half; engine applies it
- [x] 2c. "חנות הקסם" screen (shows exact effect before buying, reset once a day)
- [x] 2d. "קרב הוגן" (on by default, host decides, shown in lobby) for local and group PvP
- [x] 2e. Balance: campaign beatable without upgrades, Hard Mode assumes some; CI green

Notes: rules in `game/Upgrades.kt` (`SpellUpgrades`, `UpgradeSet`); `Wizard.upgrades` is set from
`profile.upgrades` for AI duels, bosses, Boss Rush and Survival (daily challenges use those screens).
Repo: `buyUpgrade`, `resetUpgrades`, `setFairPlay`; save version 3 gives existing players XP/2 points.
Fair play: the duel `Hello` and group `Join`/`Roster` carry upgrades + the host's choice as trailing
fields; upgrades count only when the host turned it off AND every phone is new enough
(`NetMsg.upgradesCount`, `Roster.upgradesCount`). Group casts set the stand-in foe's upgrades per caster.
Balance: campaign numbers unchanged (balanced without upgrades). Sim: Ice Witch Hard 8/20 bare → 16/20
with level-3 upgrades; Shadow Lord normal 7/20 → 16/20. Hard Mode intro suggests the shop when bare.

## Part 3 – Mega bosses
- [x] 3a. Framework: mega boss per chapter, optional, map gate, phases (4-5), giant HP bar with phase markers, intro cinematic, music intensity
  - [x] 3a-1. Engine: 9 mega bosses appended to `Boss` (after the 54 campaign bosses; `Boss.campaign`, `Boss.megas`), `MegaMech` with 18 abilities (each with a warning), `MegaSpecs` (phases, ability names, lines), art (`MegaBossArt`), taunts; first balance pass
  - [x] 3a-2. Save (mega win = its stars, campaign untouched), glowing skull gate under each chapter path, intro cinematic, giant HP bar with skull phase markers, war-drum music that builds each phase
- [x] 3b. Mega bosses chapters 1-3 (6+ abilities each, art, warnings) – built in 3a-1; `MegaSpecTest` checks 4-5 phases, 6+ named abilities, lines
- [x] 3c. Mega bosses chapters 4-6 (same)
- [x] 3d. Mega bosses chapters 7-9 (same)
- [x] 3e. Rewards (XP, title, gear, color effect, "Mega Slayer"), Mega Rush, balance 15-25%; CI green
  - [x] 3e-1. Each mega: XP, its own title, a gear item (3 hats, 3 robes, 3 staffs, new art), a special staff glow; "קוטל הענקים" for all 9 (title + profile line); "💀 קרב ענקים" (Mega Rush) on the map once 2 are beaten
  - [x] 3e-2. Final balance check: the simulated smart player (no upgrades) wins 3-7 of 30 against each mega (about 18% overall, noisy), median fight 4-6 min; full test run green

## Part 4 – Unique boss abilities
- [x] 4a. Audit: every campaign boss already had its own mechanic (BossMech), but the normal attacks were generic. New: `BossSignatures` – named signature attacks built from 12 patterns (fan, chain, zigzag, pincer, spiral, snipe, heavy, delayed, rain, cross, wave, orbit) in each boss's own shot look; a test checks no two bosses share a name or pattern+look
- [x] 4b. Chapters 1-5: 2 signatures per boss, 3 per final (named tell + warning + ring/shake/sound); a signature replaces about 1 normal attack in 4 with the same damage, spread over its shots, from the same lane
- [x] 4c. Chapters 6-9 (same); mega bosses have 7-14 named abilities each (Part 3); balance re-checked with the sim
- [x] 4d. Bestiary "📖 ספר המפלצות" (from the campaign map): bosses met so far, their attacks with tips, how to win, key spells; unknown ones are shadows (linked from the guide in Part 8)

## Part 5 – A special effect for every combo
- [x] 5a. Procedural combo effect system (shape/motion/blend/impact seeded by the pair) for generated combos — `ComboMotif`: 8 shapes × arms × spin × particle kind × color order × echo, unique for all 287 generated pairs
- [x] 5b. Signature + triple combos: spectacular moments (slow-mo, shake, bloom), sound + haptic per combo; quality setting respected (no slow-mo online, less on Medium, shake only on Low)

## Part 6 – Language setting (Hebrew / English)
- [x] 6a. Infrastructure: locales_config, AppCompat per-app locales, language option in Settings, layout direction from locale (`Lang`, `tr()`, `tools/l10n.py` moves Hebrew literals into strings.xml; Hebrew stays the default)
- [x] 6b. Move menu/settings/shop/guide text to strings.xml (en + iw)
- [x] 6c. Spells, combos, bosses, lines, gear to resources
- [x] 6d. HUD, multiplayer, remaining screens; each player sees own language (boss lines, mechanics, scenes, AI, recognizer: 3061 strings); full test run green. Balance fix found on the way: the Snow Giant and Lava Demon (chapter openers) hit too hard since Part 4 — damage ×0.7 / ×0.6

## Part 7 – Local multiplayer reliability
- [x] 7a. Handshake (versionCode + protocol version) with a clear Hebrew "update" message — says which phone is older; "Check for an update" on the older one
- [x] 7b. Reliable ordered channel: sequence numbers, acks, resend, dedupe (`ReliableLink`: cumulative acks, backoff resends, in-order delivery, epoch reset if the other app restarted)
- [x] 7c. Host-authoritative snapshots twice a second + on request after a reconnect (HP, mana, game over); the guest snaps HP, glides the host's mana, applies a missed game over
- [x] 7d. Heartbeats (5 s silence = drop), 15 s auto-reconnect with countdown, the duel resumes instead of restarting; background / screen off / calls freeze both phones; radio off shows the reason and retries; a player who leaves on purpose gets "the duel ended" instead of a reconnect
- [x] 7e. Simulated lossy transport tests (30-40% loss, duplicates, reordering, a 6 s outage, app restart); "דווח על בעיה" copies the connection log (lobby + overlays); full test run green. Group battles keep their own protocol (unchanged)

## Part 8 – Guide
- [x] 8a. Guide screen with topics + search, from Settings and main menu
- [x] 8b. 20 topics with animated illustrations and "נסה עכשיו"; a page per spell with its shape drawn again and again (Hebrew + English)
- [x] 8c. Bestiary in the guide; "?" buttons on 15 main screens open the matching topic; tests + snapshots green

## Part 9 – Better graphics, same look
- [x] 9a. Before snapshots (`GraphicsSnapshotTest`, 3 moments × 3 qualities); the arena layers render at full resolution on high (0.75 → 1.0), anti-aliased / dithered paints
- [x] 9b. Three-pass bloom (haze, glow, core); 128 px Gaussian glow and smoke sprites (softer, smoother particles)
- [x] 9c. Soft contact shadow under wizards and a casting glow on the robe; spells light the walls and floor as they fly (medium/high); menus zoom in softly
- [x] 9d. `QualityGovernor` lowers the quality one step for the fight when FPS stays under 42 for 4 s (never raises mid-fight); after snapshots compared (`docs/graphics_before_after.png`, same look); full test run + release build green

## Final
- [x] README (Hebrew + English), summary

# Upgrade shop update – progress

## Change 1 – Unlimited spell upgrades
- [x] 1a. No level limit: bonus = cap × (1 − 0.9^level) (main stat +40%, mana −10%, cooldown −10%; Utility/Nova cooldown −20%), price 100 × 1.3^level; shop shows level, exact bonus, next level and the next five levels; old saves keep their levels and get back what the old prices cost above the new ones (save version 4); daily reset kept
- [x] 1b. Upgrades count with friends (1v1, 2v2, free-for-all): every phone sends its upgrades in the handshake and the host applies them (HP and the outcome are the host's); total upgrade level shown in the duel lobby and on every wizard card in the group room; the group host also applies the attacker's upgrades when a bot is hit; "קרב הוגן" is now off by default (a saved choice of the host is kept); guide, shop text and README updated
- [x] 1c. Balance simulation at 0 / 10 / 25 / 50 / 100 total levels (`BossBalanceTest.upgradeLevelsHelpButNeverTrivialize`). Chapter finals and mega bosses adapt to `UpgradeSet.strength()` (HP +35%, damage +15% of it); Hard Mode HP 1.3 → 1.2 and no adaptation (expects moderate upgrades); campaign without upgrades unchanged. Wins /20 at 0→10→25→50→100 levels: finals about 8→11→14→16→15, mega bosses 4→5→9→12→12, Hard (Ice Witch) 3→4→9→9→13

# Attack effects and gear update – progress

## Part 1 – Attack VFX and SFX
- [x] 1a. Sound: separate sliders for music, effects and voices in Settings (old on/off switches become 0 or the default volume; the engine follows the slider while dragging and plays a sample). Layered sounds for each of the 11 elements: a charge-up on cast, a flight whoosh and two impact variants (fire roar and crackle, ice chime and shatter, lightning zap and thunder, earth boom and gravel, shadow whisper, light shimmer and choir, arcane hum, water splash, air gust, nature crunch, time bell and ticks), random pitch and volume on every sound, a low boom under strong hits, and the music ducks for a moment on big hits. New wordless voices (formant synthesis): boss roar, growl and laugh, wizard effort and pain, a cheer, and muttering under speech bubbles
- [x] 1b. Impact feel: strong hits freeze the action for 50–80 ms (hit-stop; offline the whole fight waits, in a network duel only the picture, so the two phones stay in step); screen shake, flash, vibration and voice scale with the hit's strength; damage numbers jump out of the hit, land with a bounce and wobble in size (big hits are bigger and golden)
- [x] 1c. Every attack in three stages (`fx/AttackFx`), for the player, the AI, bosses and combos: cast – a rune circle spins open at the hand (its star has 3–7 points by element), motes gather into it and a glow swells; travel – a pulsing outer halo, a white-hot core, element motes shed behind (embers, frost glints, sparks, dust, shadow smoke) and the arena takes on the shot's tint as it passes; impact – white flash and colored bloom, a fast shockwave and a ring along the floor, sparks and smoke, and the element's remains (embers and a scorch, ice spikes and frost, jumping electric arcs, flying rocks and cracks, splash and a puddle, gusts, leaves, a dark pool, light rays, an arcane rune, a clock winding back). Shields show ripples on the side that was hit with sparks skidding off (a reflect also flings a streak back); misses and fizzles make a small poof. Snapshots: `AttackStagesSnapshotTest`
- [x] 1d. Boss telegraphs: every big boss attack (all chapters and mega bosses) shows a glowing warning zone where it will land, hazard rings closing in, a fill line for the charge and chevrons running down from the boss, pulsing faster as it fills; a rising charge-up sound stretched to the wind-up, a roar, and an impact burst when it lands. Performance: particles and attack effects live in fixed pools (no allocation in a fight); the share of particles made follows the graphics quality (55% / 80% / 100%) and halves when the pool is nearly full; the existing `QualityGovernor` still lowers the quality for the fight when FPS stays low

## Part 2 – More detailed gear
- [x] 2a. Catalog: 24 hats, 24 robes and 24 staffs (7 + 8 + 6 new; old ids and unlocks kept), four rarities (common / rare / epic / legendary), 12 matching sets, shop prices by rarity (400 / 1,200 / 3,000 magic points, weighed against spell upgrades; legendaries are never sold) and new unlock goals: finishing a chapter, 3 stars on N bosses, hard mode, the full boss rush, all the giants. Bought items are saved as `gear_owned`; old saves keep everything they had
- [x] 2b. Drawing: cloth shading and folds that sway with the hem; trims by rarity (silver for rare, gold with embroidery for epic, glowing runes woven into the hem for legendary) and a collar with a glowing gem; staff crystals pulse in the staff's own tip color, with sparks circling epic and legendary ones; legendary gear has runes orbiting the wizard and rising motes; a full set adds a turning two-colored ring and rising aura flames. In a fight the staff flares its tip color at the hand and leaves its own sparkle along the spell (dots, diamonds, stars, wisps, snow, bubbles, leaves, sand, zaps, embers, feathers, runes); legendary gear adds a golden ring on cast and a two-strand spiral trail. All looks only
- [x] 2c. The Magic Shop has two tabs; "ארון בגדים" has a big animated preview, try-on of any item, a buy button (the item is worn right away), how to get every earned item, the daily deal (3 shop items at 25–50% off, new each day) and filters by type, rarity and mine / locked. The wardrobe screen shows rarities too. The full outfit already travels in the Hello message (1 vs 1 and group battles), and auras, runes and staff trails come from the item ids, so friends see all of it

# Big polish update – progress
Order: quick fixes first (10, 11, 12, 3, 2), then the rest. Every ticked line is committed and pushed.

## Part 10 – Remove the hidden bonus
- [x] 10a. The personal bonus is gone: its hash, its logic and its test. `SpellPower` now only applies shop upgrades; a test checks that every name (including the old one) gets exactly the same results for every spell

## Part 11 – "+0" heal numbers
- [x] 11a. Root cause: some bosses heal a little every frame and each crumb showed its own number (cut down to "+0"), and a heal at full HP showed the amount asked for, not the amount healed. Now heal events carry only what was really healed (none at full HP), small heals and every tick (heal or damage) are summed per side and kind and shown about every 0.6 s, numbers are rounded and never below 1 (damage, combo, expansion boss and group battle numbers too). Test: `NumberPopupTest`

## Part 12 – Boss Rush: invisible bosses
- [x] 12a. Root cause: nothing carries over between Rush fights (each one gets a fresh engine, brain and scene; a pixel test renders every boss with and without its drawing to prove it shows). The "invisible, still casting, can't be hit" bosses came from hiding moves with no guaranteed end or hint: a flying boss (Dragon, God of Chaos phase 1) is out of reach for long stretches when lightning isn't in the loadout, the giants' "dive" kept the boss fully drawn while every spell passed through, and copies could be left with no real boss among them. The scene's frame-rate hook is now re-bound for every new Rush fight as well
- [x] 12b. Safety rule: a boss can't stay hidden or untargetable for more than a few seconds by mistake; on-purpose hiding always has a visual hint and a limit. Test: the full Boss Rush and Mega Rush, every boss visible, on screen and hittable at the start and after every phase change. Done: `BossBrain.outOfReach` / `hiddenLeft`, a watchdog that brings the boss back (visible, landed, real figure, hiding ended, "הבוס נחשף" warning) after 8 s; every on-purpose hiding move reports its time left and a pale ring around the boss empties as it runs out; the giants' dive now fades them out. `BossRushVisibilityTest` (63 bosses, pixel checks every second and after every phase change, plus stuck-hiding, lost-copy and no-lightning-dragon cases)

## Part 3 – Retreating in survival counts as death
- [x] 3a. Quitting survival gives the score, XP, coins and records earned so far and shows the game over screen with stats. Done: the pause menu's "נסיגה" (with a note that it counts as a fall) and the back gesture both end the run with `SurvivalDirector.retreat()` / `DuelEngine.concede()`, from any moment (mid-wave, paused, while picking an upgrade); the game over screen records score, XP and leaderboard as usual and says "נסיגה מהקרב". Pause also works on the upgrade screen now. (Coins arrive with part 7.) Tests in `SurvivalTest`

## Part 2 – Survival never gets stuck
- [x] 2a. 60+ survival upgrades: stackable ones with diminishing returns and rare legendary ones. Done (`SurvivalUpgrades.kt`): 70+ upgrades from 54 perks, damage for every damaging spell and every element (only offered when the loadout has them), crits, execute, splash, banes per enemy kind, regeneration, armor, fizzle, thorns, mana, cooldowns, score perks, horde debuffs; 9 legendary ones from wave 5 (Phoenix Feather, High Magic, Master of Time, Chain Storm, Aegis, Midas Touch, Soul Harvest, Starfall, Everlasting). Each level adds 15% less than the one before; caps keep armor, crit, haste and the rest in check. Root cause of the wave-35 freeze: only 34 levels existed and `offers()` returned an empty list
- [x] 2b. Always 3 valid choices (fallbacks when the pool runs out), "דלג" (skip), limited rerolls, pause and exit at any moment including the upgrade screen. Done: weighted by rarity, bonus choices that never run out (full recovery, treasure, power shard) fill in; "דלג" gives points; 2 rerolls plus one every 10 waves; rarity colors and labels on the cards
- [x] 2c. Test: survival runs to wave 200 automatically and never gets stuck (`SurvivalUpgradeTest`, plus catalog, diminishing returns, maxed-out pool, skip / reroll and phoenix tests)

## Part 1 – Menus and UI redesign
- [x] 1a. Style kit: display font for titles with shadows and glow, ornate banner frames (metal/gold border, bevel, gradient, texture) with a theme per section, press animation. Suez One (titles) and Rubik (body), both OFL, licenses in assets/licenses. `ui/Ornate.kt`: `Fonts`, `TitleText`, `pressScale`, `ornateFrame`/`drawOrnateFrame`, `MagicBackdrop` (animated night sky with parallax motes, used by every FullScreenBox), `OrnateDivider`. MagicButton and Panel use the frame
- [x] 1b. Emblems drawn in code (layered, gradients, highlights, outlines, shadows) for every section. `ui/Emblems.kt`: `Emblem(EmblemKind)` with 16 animated emblems (daily hourglass on fire + trophy, training dummy + target, journey book, survival shield + swords, AI brain + crystals, duel phones + swords, group wizards + flags, spellbook, shop chest + money bag, wardrobe robe, settings gear, guide scroll, rank skull crown, gold coin with spin, play staff + sword, multiplayer hats + bolt). Test `EmblemSheetTest` (saves `emblems.png`)
- [x] 1c. Main screen: player header (avatar, name, title, level, wins, XP bar, rank emblem, coins) and big banners; bottom bar with Settings and Guide. `ui/Hubs.kt`: `PlayerHeader` (rank emblem with level badge, name, title, level and wins, glowing XP bar with a running light, magic points chip; the coin chip comes with Part 7), `SectionBanner` (themed ornate banner with light sweep, emblem and badge), `DailyBanner`, `BarButton`. Main screen: daily, campaign, the 4 hubs, Settings and Guide. Old `MenuScreen` removed from MenuScreens.kt
- [x] 1d. Fewer menus: hubs for Play, Multiplayer, Spellbook, Shop & Wardrobe; in-between screens merged. `Screen.Hub(HubKind)` + `HubScreen`: Play (training, survival, vs computer, daily), Multiplayer (local duel, group battle with spectating), Spellbook (loadout, spells and combos, spell upgrades), Shop & Wardrobe (magic shop, wardrobe, spell colors). Emblems ORB and PALETTE added. `UiFlowTest` walks the hubs (helpers `hub()`, `toMenu()`, `waitMenu()`); test tags `hub_PLAY/MULTI/SPELLBOOK/SHOP`, `menuDaily`, `menuCampaign`, `menuShop`, `menuGuide`. TitleText's shadow layer is hidden from accessibility
- [x] 1e. New style on the campaign map, shop, wardrobe, spellbook, settings and guide. Done: `ScreenHeader` takes the screen's emblem and tint and draws an ornate divider (14 screens); `Modifier.tabFrame` (ornate frame when selected, dark inset otherwise) on all tabs and choice chips (settings, spellbook, loadout, shop, wardrobe, spell colors, campaign chapters, bestiary, arenas, training, group lobby); campaign map nodes are metal medallions with studs (`Modifier.medallion`), glowing on the next boss. Full test run: 264 tests pass
- [x] 1f. New style on results, lobby, survival upgrade picker and dialogs; screen transitions and animated parallax backgrounds. Done: `ResultHeader` (emblem pops in over turning light rays or a red haze; trophy for a win, skull crown for a legendary win, shield for a loss) on duel, boss, survival and group results; survival upgrade cards are ornate frames in the rarity color with the icon in a medallion and rise in one by one; menu transitions slide by direction (forward or back, mirrored in Hebrew) with a slight zoom; `MagicBackdrop` got parallax scenery (moon, far ridge with a castle and lit windows, mist, nearer hills drifting faster). Emblem TROPHY added. Upgrade icons that need Android 9+ were swapped for older emoji. Test `ResultsShotTest` (results_headers.png, survival_upgrades.png)

## Part 7 – Gold coins
- [x] 7a. "מטבעות זהב": a new currency, dropped by bosses (more for harder bosses, mega bosses, 3 stars and first kills), survival and daily challenges; shown in the header with an animated coin. `game/Coins.kt` holds every rule: boss base 8 + 4/chapter (+12 for a final, mega 60 + 8/chapter); first kill ×3, repeat ¼ (min 2), new 3 stars +base; easy ½, hard ×1.5; Boss Rush per boss (+ finish bonus); survival 3/wave + kills/6 + 20 every 10 waves; daily 25 + 2/streak day (max 30). Save `gold_coins`, save version 5: an old save gets what its beaten bosses would have paid (first kill + 3-star bonus), once. `repo.addCoins`, `DailyOutcome.coins`. UI: `CoinChip` (spinning coin) in the header, `CoinAmount` on boss, rush and survival results and in the daily toast. Test `CoinsTest`
- [x] 7b. Coin-only shop items: exclusive outfit sets, legendary staffs and special spell trail effects
  - `GearUnlock.Coins(price)`: never earned by playing, not in the magic-point shop or its deals, never worn by computer wizards
  - Two outfit sets sold only for coins: Golden Sun (crown with blazing rays, white-gold robe with a sun disc, sun staff) and Aurora (hood, robe and cape with rippling northern lights, birch staff with light ribbons)
  - Legendary staffs: Comet (a comet circling the crystal) and Prism (a floating prism splitting rainbow beams)
  - Spell trail effects: Stardust, Blue Flame and Aurora (aura, trail and impact in the duel scene, and in the spell colors preview)
  - Owned keys live in the existing `gear_owned` set (`e<id>` for effects), so no migration is needed
  - Wardrobe shop: a "Gold coin exclusives" panel, the coin balance, coin prices on cards and a coin buy button on try-on; spell colors: buy a coin effect in place
  - Tests: `CoinShopTest`, `ShopScreenTest.coinExclusivesBuyWithGoldCoins`, gear and color snapshots

## Part 5 – Save and resume boss fights
- [x] 5a. Full fight state saved (boss HP and phase, my HP and mana, cooldowns, effects, time); one saved fight, with a warning before overwriting
  - `game/FightSave.kt`: `capture` / `restore` / `summary`. Reads by reflection every number, boolean, enum and number array of both wizards (HP, mana, cooldowns, combo cooldowns, every buff and debuff), the boss mechanic (phase stage, timers, counters, twin HP...) and the shared boss visuals, plus tentacles, boss copies, used triple combos, a sealed spell, the fight clock and the brain's pacing. Spells in mid-air and a special being charged are dropped; the fight goes on after the usual countdown. Unknown or renamed fields are skipped, so old saves still load
  - Saved in `saved_fight` (one at a time); `Profile.savedFight` is a summary (boss, difficulty, HP, phase, time). Taking it out to play deletes it, so a fight can't be replayed from the same save
  - Test `FightSaveTest`: all 63 bosses are saved mid-fight (18 of them in a later phase), restored into a fresh fight identically, and fight on; bad saves and saves for another boss or difficulty are refused
- [x] 5b. "שמור ויצא" and "פרוש" on quitting a boss fight; "המשך קרב" on the campaign map
  - Boss fight pause: continue, "💾 שמור ויצא" (only while the fight is on), "🏳 פרוש" (ends without saving), with a short explanation; when another fight is already saved it asks "להחליף את הקרב השמור?" first
  - Campaign map: a "המשך קרב" card with the boss portrait, difficulty, phase, both HP bars and the fight time, plus "מחיקת הקרב השמור" with a confirmation
  - `UiFlowTest`: save and exit, continue from the map, save again, the overwrite warning, delete, retreat

## Part 4 – 10+ new survival creatures
- [x] 4a. 13 new creatures from wave 12 to 29, each drawn in code with its own animation, attack and shot look: wisp (jumps to another spot after each shot), skeleton archer (double arrow), acid slime (splits into two slimelings; acid poisons), mirror knight (raises a mirror: single spells bounce off, combos and dual casts get through), frost witch (her ice slows you), bomb beetle (never attacks; its fuse counts down and it explodes unless killed first), totem (never attacks; while it stands the others take 40% less damage), necromancer (raises one fallen creature once), storm cloud (lightning can't hurt it, ice deals ×1.5), assassin (can only be hit while it strikes), young dragon (pure fire can't hurt it; triple breath), bat swarm (bites heal the whole horde)
- [x] 4b. A mini-boss leads every 10th wave with an escort: Troll King (every third blow a slam that stuns), Banshee (wail seals one of your spells for 5 s), Bone Dragon (ghost fire on all three lanes), Demon Lord (summons imps); big title + gong + ring; no-stuck rules kept (passive creatures never alone, one totem/beetle/necromancer/assassin at most, hiding always ends, legendary shots get through everything); `SurvivalCreaturesTest` (12 tests) + `creatures_*` snapshots
- [x] 4c. The first time a player ever meets a new creature or a mini-boss, the game holds on a card (picture, what it does, how to beat it; several new ones in a wave come in turn); met creatures are saved in the profile (`seen_creatures`, nothing else touched). The bestiary has a new "⚔ Survival" tab with all 22 creatures (shadows until met; the first five count once a run reached their wave) – stats, description and how to beat it. Tests: `SeenCreaturesTest`, card test in `SurvivalCreaturesTest`, `BestiaryTest` (card + tab, snapshots)

## Part 6 – New worlds and story
- [ ] 6a. The campaign story, and for every existing boss a backstory, a reason to fight, intro and defeat lines
- [ ] 6b. Story card before the fight and in the bestiary; world intro cards
- [ ] 6c. World 10: "מפעל השעונים" (6 bosses + mega boss)
- [ ] 6d. World 11: "הרי הקריסטל"
- [ ] 6e. World 12: "קרקס המקוללים"
- [ ] 6f. World 13: "ממלכת החלומות"
- [ ] 6g. World 14: "השער השמימי"; balance simulation on all new bosses

## Part 8 – Real character designs
- [ ] 8a. My wizard as a full-body character (face and eyes, hair, arms and hands, draping robe, boots, staff); gear layered on the body
- [ ] 8b. Animations: idle breathing, casting, hit, victory, defeat
- [ ] 8c. AI wizards and opponents redesigned
- [ ] 8d. Bosses redesigned as detailed creatures with idle, attack, hurt and phase-change animations

## Part 9 – Graphics and animation
- [ ] 9a. Richer backgrounds with depth and parallax, better lighting
- [ ] 9b. Cinematic boss intros, easing everywhere, juicier feedback
- [ ] 9c. Before/after snapshots of key screens

## Final
- [ ] README (Hebrew and English), full test run, CI
