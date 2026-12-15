/** Enemy AI states, shared by the AI systems, the damage pipeline and presentation. */
export const AiState = {
  /** Arriving through a spawn mark. */
  Emerge: 0,
  Approach: 1,
  /** Telegraphing an attack (aiX/aiY say where). */
  Windup: 2,
  Strike: 3,
  Recover: 4,
  /** Poise broken (Bulwark: shield down). */
  Stagger: 5,
  /** Sparkling about to burst. */
  Fuse: 6,
  /** Cinderhulk: forge vents, open to extra damage. */
  Vent: 7,
  /** Cinderhulk: phase change roar, untouchable. */
  Roar: 8,
  /** Cinderhulk: raining meteors / summoning lava (moves slowly, untargetable attacks). */
  Channel: 9,
} as const;

export type AiStateId = (typeof AiState)[keyof typeof AiState];
