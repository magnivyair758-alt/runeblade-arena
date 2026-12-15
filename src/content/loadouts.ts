/**
 * Loadouts: 1 weapon, 3 spells, 1 ultimate (SPEC §5). Training offers these so every reaction can
 * be triggered from one loadout (docs/DECISIONS.md D-026). The full presets of SPEC §5.4 arrive
 * as their spells are built.
 */

import {
  BLADE_TEMPEST,
  BLINK,
  CHAIN_LIGHTNING,
  FIREBALL,
  FROST_NOVA,
  ICE_SHARDS,
  TIDAL_WAVE,
  type SpellDef,
} from './spells';
import { ARCANE_STAFF, RUNEBLADE, type WeaponDef } from './weapons';

export interface Loadout {
  readonly id: string;
  /** i18n key of the loadout name. */
  readonly nameKey: string;
  readonly weapon: WeaponDef;
  readonly spells: readonly [SpellDef, SpellDef, SpellDef];
  readonly ultimate: SpellDef;
}

/** Spellblade (SPEC §5.4): freeze with Frost Nova and a shard, shatter with the third sword hit. */
export const SPELLBLADE: Loadout = {
  id: 'spellblade',
  nameKey: 'loadout.spellblade',
  weapon: RUNEBLADE,
  // Frost Nova and Ice Shards come first: the two the player sees (D-033).
  spells: [FROST_NOVA, ICE_SHARDS, BLINK],
  ultimate: BLADE_TEMPEST,
};

/** Elementalist: fire, frost and tide on the staff; ignite, steam, douse and flash-freeze. */
export const ELEMENTALIST: Loadout = {
  id: 'elementalist',
  nameKey: 'loadout.elementalist',
  weapon: ARCANE_STAFF,
  spells: [FIREBALL, ICE_SHARDS, TIDAL_WAVE],
  ultimate: BLADE_TEMPEST,
};

/** Stormcaller: soak a group, then conduct lightning through it; sparks on oil. */
export const STORMCALLER: Loadout = {
  id: 'stormcaller',
  nameKey: 'loadout.stormcaller',
  weapon: ARCANE_STAFF,
  spells: [CHAIN_LIGHTNING, TIDAL_WAVE, BLINK],
  ultimate: BLADE_TEMPEST,
};

export const TRAINING_LOADOUTS: readonly Loadout[] = [SPELLBLADE, ELEMENTALIST, STORMCALLER];
