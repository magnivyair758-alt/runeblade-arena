/**
 * Arena definitions. Phase 0 ships the Training Sanctum used by the movement sandbox; the four
 * biome arenas (SPEC §6.2) arrive with their phases.
 */

export interface SpawnPoint {
  readonly x: number;
  readonly y: number;
}

export interface ArenaPalette {
  /** Deep base colour of the floor. */
  readonly floor: number;
  /** Lighter stone colour mixed into floor tiles. */
  readonly stone: number;
  /** Mortar lines between tiles. */
  readonly mortar: number;
  /** Glowing inlays (rune circle, border). */
  readonly rune: number;
  /** Rim light on wall tops. */
  readonly rim: number;
  /** Ambient light colour. */
  readonly ambient: number;
  /** Ambient floating motes. */
  readonly mote: number;
}

export interface ArenaDef {
  readonly id: string;
  /** i18n key of the arena's display name. */
  readonly nameKey: 'arena.sanctum';
  /** Playable width in world units. */
  readonly width: number;
  /** Playable height in world units. */
  readonly height: number;
  /** Thickness of the wall band drawn around the playable area. */
  readonly wall: number;
  /** Floor tile size in world units. */
  readonly tile: number;
  /** Spawn points for players 1 to 4. */
  readonly spawns: readonly SpawnPoint[];
  readonly palette: ArenaPalette;
  /** Seed of the procedural floor art. */
  readonly artSeed: number;
}

export const TRAINING_SANCTUM: ArenaDef = {
  id: 'sanctum',
  nameKey: 'arena.sanctum',
  width: 2400,
  height: 1440,
  wall: 96,
  tile: 96,
  spawns: [
    { x: 1200, y: 720 },
    { x: 900, y: 720 },
    { x: 1500, y: 720 },
    { x: 1200, y: 1000 },
  ],
  palette: {
    floor: 0x0d0c16,
    stone: 0x1d1b2b,
    mortar: 0x06050b,
    rune: 0xffcf6e,
    rim: 0xffe3a3,
    ambient: 0x6a62a8,
    mote: 0xffe9b8,
  },
  artSeed: 0x5a7c7a,
};
