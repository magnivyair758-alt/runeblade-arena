/**
 * Arena definitions: the Training Sanctum, and the Ember Forge (SPEC §6.2) with three room
 * layouts and a boss layout. Stormspire, Frost Hollow and Verdant Ruins arrive in Phase 9.
 */

import { cos16, length2, sin16 } from '../core/dmath';

export interface SpawnPoint {
  readonly x: number;
  readonly y: number;
}

/** Ground props that take part in reactions (SPEC §4.6). */
export interface ArenaProp {
  readonly kind: 'oil' | 'grass' | 'lava';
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
  readonly nameKey: 'arena.sanctum' | 'arena.emberForge';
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
  /** Solid blocks (pillars, anvils): nothing walks or flies through them. */
  readonly blocks: readonly Block[];
  /** Oil barrels that explode when broken. */
  readonly barrels: readonly SpawnPoint[];
  /** Braziers: light and fire (presentation), drawn on solid stands. */
  readonly braziers: readonly SpawnPoint[];
  /** Where enemies may enter. */
  readonly enemySpawns: readonly SpawnPoint[];
}

/** An axis-aligned solid rectangle, in world units. */
export interface Block {
  readonly x: number;
  readonly y: number;
  readonly w: number;
  readonly h: number;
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
  blocks: [],
  barrels: [],
  braziers: [],
  enemySpawns: [],
};

/** A lava crack from (x1, y1) to (x2, y2): a chain of overlapping circles. */
function crack(x1: number, y1: number, x2: number, y2: number, radius = 34): ArenaProp[] {
  const len = length2(x2 - x1, y2 - y1);
  const n = Math.max(1, Math.round(len / (radius * 1.3)));
  return Array.from({ length: n + 1 }, (_, k) => ({
    kind: 'lava' as const,
    x: Math.round(x1 + ((x2 - x1) * k) / n),
    y: Math.round(y1 + ((y2 - y1) * k) / n),
    radius,
  }));
}

const FORGE_PALETTE: ArenaPalette = {
  floor: 0x121014,
  stone: 0x2b2524,
  mortar: 0x070507,
  rune: 0xff8a3a,
  rim: 0xffb070,
  ambient: 0x6a3020,
  mote: 0xffa05a,
};

const FORGE_BASE = {
  id: 'emberForge',
  nameKey: 'arena.emberForge',
  width: 2400,
  height: 1440,
  wall: 96,
  tile: 96,
  palette: FORGE_PALETTE,
  artSeed: 0xf0e6e,
  dummies: [],
  spawns: [
    { x: 1200, y: 720 },
    { x: 1100, y: 720 },
    { x: 1300, y: 720 },
    { x: 1200, y: 830 },
  ],
  braziers: [
    { x: 200, y: 200 },
    { x: 2200, y: 200 },
    { x: 200, y: 1240 },
    { x: 2200, y: 1240 },
  ],
  enemySpawns: [
    { x: 260, y: 720 },
    { x: 2140, y: 720 },
    { x: 1200, y: 180 },
    { x: 1200, y: 1260 },
    { x: 420, y: 300 },
    { x: 1980, y: 300 },
    { x: 420, y: 1140 },
    { x: 1980, y: 1140 },
  ],
} as const;

/** Room 1: four iron pillars and two diagonal cracks. */
export const FORGE_HALL: ArenaDef = {
  ...FORGE_BASE,
  blocks: [
    { x: 700, y: 380, w: 120, h: 120 },
    { x: 1580, y: 380, w: 120, h: 120 },
    { x: 700, y: 940, w: 120, h: 120 },
    { x: 1580, y: 940, w: 120, h: 120 },
  ],
  props: [
    ...crack(330, 1100, 640, 900),
    ...crack(1760, 540, 2070, 340),
    { kind: 'oil', x: 1200, y: 300, radius: 70 },
  ],
  barrels: [
    { x: 900, y: 300 },
    { x: 1500, y: 1140 },
    { x: 560, y: 720 },
    { x: 1840, y: 720 },
  ],
};

/** Room 2: a lava river across the middle with two crossings, and the great anvil. */
export const FORGE_RIVER: ArenaDef = {
  ...FORGE_BASE,
  blocks: [
    { x: 1140, y: 300, w: 120, h: 90 },
    { x: 1140, y: 1050, w: 120, h: 90 },
  ],
  props: [
    ...crack(300, 600, 820, 600, 38),
    ...crack(1060, 560, 1340, 560, 38),
    ...crack(1580, 600, 2100, 600, 38),
  ],
  barrels: [
    { x: 600, y: 320 },
    { x: 1800, y: 320 },
    { x: 700, y: 1100 },
    { x: 1700, y: 1100 },
    { x: 1200, y: 860 },
  ],
};

/** Room 3: a ring of six pillars and lava pooling in the corners. */
export const FORGE_RING: ArenaDef = {
  ...FORGE_BASE,
  blocks: [0, 1, 2, 3, 4, 5].map((k) => {
    const a = Math.round(((k * 2 + 1) / 12) * 65536) & 0xffff;
    return {
      x: Math.round(1200 + cos16(a) * 470 - 50),
      y: Math.round(720 + sin16(a) * 360 - 50),
      w: 100,
      h: 100,
    };
  }),
  props: [
    ...crack(160, 160, 420, 300),
    ...crack(2240, 160, 1980, 300),
    ...crack(160, 1280, 420, 1140),
    ...crack(2240, 1280, 1980, 1140),
    { kind: 'oil', x: 1200, y: 720, radius: 80 },
  ],
  barrels: [
    { x: 1200, y: 300 },
    { x: 1200, y: 1140 },
    { x: 560, y: 720 },
    { x: 1840, y: 720 },
  ],
};

/** The Cinderhulk's chamber: open floor, cracks along the edges, four short columns. */
export const FORGE_HEART: ArenaDef = {
  ...FORGE_BASE,
  spawns: [
    { x: 1200, y: 1100 },
    { x: 1100, y: 1100 },
    { x: 1300, y: 1100 },
    { x: 1200, y: 1200 },
  ],
  blocks: [
    { x: 520, y: 340, w: 90, h: 90 },
    { x: 1790, y: 340, w: 90, h: 90 },
    { x: 520, y: 1010, w: 90, h: 90 },
    { x: 1790, y: 1010, w: 90, h: 90 },
  ],
  props: [...crack(200, 560, 200, 880, 32), ...crack(2200, 560, 2200, 880, 32)],
  barrels: [
    { x: 900, y: 1200 },
    { x: 1500, y: 1200 },
  ],
};

/** The Battleground: the ring of pillars, fighters starting in the four corners. */
export const FORGE_PIT: ArenaDef = {
  ...FORGE_RING,
  spawns: [
    { x: 480, y: 330 },
    { x: 1920, y: 1110 },
    { x: 1920, y: 330 },
    { x: 480, y: 1110 },
  ],
};

/** The rooms of an Ember Forge run: three fights, then the boss. */
export const EMBER_FORGE_ROOMS: readonly ArenaDef[] = [
  FORGE_HALL,
  FORGE_RIVER,
  FORGE_RING,
  FORGE_HEART,
];
