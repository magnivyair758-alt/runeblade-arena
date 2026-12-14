/**
 * Elements (SPEC §4.5, §4.6). Every hit carries one; reactions come from element meeting status.
 */

export const Element = {
  Physical: 0,
  Fire: 1,
  Frost: 2,
  Storm: 3,
  Tide: 4,
  Nature: 5,
  Arcane: 6,
} as const;

export type ElementId = (typeof Element)[keyof typeof Element];
