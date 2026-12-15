/**
 * Gauntlet run plan for the Ember Forge (SPEC §6.1): three rooms of waves, then the Cinderhulk.
 * The wave director spends each wave's budget on the room's species, seeded by the run.
 */

import { EMBER_FORGE_ROOMS, type ArenaDef } from './arenas';
import { Species, type SpeciesId } from './enemies';

export interface RoomPlan {
  readonly arena: ArenaDef;
  /** Budget points per wave. Empty for the boss room. */
  readonly waves: readonly number[];
  readonly species: readonly SpeciesId[];
  /** Species the room introduces: the first wave always includes it. */
  readonly debut: SpeciesId | null;
  readonly boss: boolean;
}

export const EMBER_FORGE_RUN: readonly RoomPlan[] = [
  {
    arena: EMBER_FORGE_ROOMS[0],
    waves: [9, 12, 14, 17, 19],
    species: [Species.Husk, Species.Slinger, Species.Sparkling],
    debut: Species.Husk,
    boss: false,
  },
  {
    arena: EMBER_FORGE_ROOMS[1],
    waves: [13, 16, 18, 21],
    species: [Species.Husk, Species.Slinger, Species.Sparkling, Species.Bulwark],
    debut: Species.Bulwark,
    boss: false,
  },
  {
    arena: EMBER_FORGE_ROOMS[2],
    waves: [16, 18, 21, 23, 26],
    species: [Species.Husk, Species.Slinger, Species.Sparkling, Species.Bulwark, Species.Hexer],
    debut: Species.Hexer,
    boss: false,
  },
  {
    arena: EMBER_FORGE_ROOMS[3],
    waves: [],
    species: [],
    debut: null,
    boss: true,
  },
];

export const RUN_TIMING = {
  introS: 2,
  bossIntroS: 3,
  clearS: 1.6,
  /** Simple mode (D-033): a cleared room grants a random boon at once, no choice screen. */
  autoBoon: true as boolean,
  travelS: 1.2,
  /** A wave also starts when the last one has stood this long. */
  waveMaxS: 24,
  /** ...but never sooner than this after the last one, so rooms have a rhythm. */
  waveMinS: 12,
  /** Seconds between a spawn mark appearing and the enemy arriving. */
  spawnTelegraphS: 1,
  /** Most enemies alive at once; the director waits below it. */
  maxAlive: 16,
  /** Next wave comes when this share of the current one (or fewer) is left. */
  nextWaveAt: 0.25,
  /** Health restored to each fighter when a room is cleared, as a share of maximum. */
  clearHeal: 0.25,
  /** Seconds to pick a boon before the first one is taken for you (online fairness). */
  chooseMaxS: 60,
} as const;
