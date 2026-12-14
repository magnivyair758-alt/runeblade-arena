/**
 * Colour language (SPEC §7.2). Element colours are reserved for spells and their effects; teams are
 * told apart by ring, outline and nameplate shape, with team colours outside the element set.
 * Colorblind modes (Phase 5) remap these tables.
 */

export type Element = 'fire' | 'frost' | 'storm' | 'tide' | 'nature' | 'arcane' | 'physical';

export interface ElementColor {
  readonly core: number;
  readonly glow: number;
}

export const ELEMENT_COLORS: Readonly<Record<Element, ElementColor>> = {
  fire: { core: 0xff6a2b, glow: 0xffd166 },
  frost: { core: 0x7fdbff, glow: 0xe8fcff },
  storm: { core: 0xb388ff, glow: 0xffffff },
  tide: { core: 0x3a7bff, glow: 0x9ec5ff },
  nature: { core: 0x6be06b, glow: 0xd7ff8a },
  arcane: { core: 0xff4fd8, glow: 0xffc2f2 },
  physical: { core: 0xf2f2f2, glow: 0xffe3a3 },
};

/** Enemy telegraphs only: never used for anything friendly. Fill at 35% alpha. */
export const DANGER = { core: 0xff3b3b, fillAlpha: 0.35 } as const;

export type TeamShape = 'circle' | 'triangle' | 'square' | 'diamond';

export interface TeamStyle {
  readonly color: number;
  readonly shape: TeamShape;
}

/** Player slots 1 to 4. */
export const TEAM_STYLES: readonly TeamStyle[] = [
  { color: 0xffb020, shape: 'circle' },
  { color: 0x1fc7a8, shape: 'triangle' },
  { color: 0xff8a5c, shape: 'square' },
  { color: 0x9aa8ff, shape: 'diamond' },
];
