/**
 * Engine constants that are not gameplay tuning. Gameplay numbers live in src/content/tuning.ts.
 */

/** Every device sees the same gameplay area in world units (SPEC §7.1). */
export const VIEW_WIDTH = 1920;
export const VIEW_HEIGHT = 1080;

/** After a stall the fixed-step loop catches up at most this many ticks (SPEC §14.2 invariant 2). */
export const MAX_CATCH_UP_TICKS = 5;

/** Same-device and online player slots. */
export const MAX_PLAYERS = 4;

/** Capacity of the actor store: fighters, enemies and bosses. */
export const ACTOR_CAPACITY = 128;
