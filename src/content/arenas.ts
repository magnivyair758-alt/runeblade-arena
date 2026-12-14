/**
 * Arena definitions. Phase 0 ships the Training Sanctum used by the movement sandbox; the four
 * biome arenas (SPEC §6.2) arrive with their phases.
 */

export interface SpawnPoint {
  readonly x: number;
  readonly y: number;
}

/** Ground props that take part in reactions (SPEC §4.6). */
export interface ArenaProp {
  readonly kind: 'oil' | 'grass';
  readonly x: number;
  readonly y: number;
  readonly radius: number;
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
  readonly props: readonly ArenaProp[];
  /** Training dummy posts (Training only). */
  readonly dummies: readonly SpawnPoint[];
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
    floor: 0x0b0a12,
    stone: 0x1c1a26,
    mortar: 0x040308,
    rune: 0xffc861,
    rim: 0xffe3a3,
    ambient: 0x4f5b92,
    mote: 0xffe2a8,
  },
  artSeed: 0x5a7c7a,
  props: [
    // An oil spill to the north-west with a dummy standing in it: Ignition and Spark.
    { kind: 'oil', x: 640, y: 470, radius: 86 },
    // A trail of grass and vines to the south-west: Wildfire.
    { kind: 'grass', x: 470, y: 930, radius: 62 },
    { kind: 'grass', x: 560, y: 990, radius: 58 },
    { kind: 'grass', x: 655, y: 1035, radius: 64 },
    { kind: 'grass', x: 760, y: 1060, radius: 58 },
    { kind: 'grass', x: 865, y: 1070, radius: 62 },
    { kind: 'grass', x: 965, y: 1110, radius: 56 },
  ],
  dummies: [
    // The trio ahead of the spawn: combos, chains and conduction.
    { x: 1500, y: 720 },
    { x: 1450, y: 550 },
    { x: 1450, y: 890 },
    // In the oil and in the grass.
    { x: 640, y: 470 },
    { x: 700, y: 1045 },
    // A loose line to the east for waves.
    { x: 1950, y: 600 },
    { x: 2000, y: 760 },
    { x: 1950, y: 920 },
  ],
};
