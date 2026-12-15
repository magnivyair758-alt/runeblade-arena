/**
 * Actor storage as a struct of arrays (see docs/ARCHITECTURE.md, "Entity storage").
 *
 * Every combat actor (fighters, training dummies; enemies and bosses later) is an index into these
 * typed arrays. Typed arrays make the state trivial to hash, snapshot, copy for prediction and
 * encode for the network, and they never allocate while a match runs.
 */

export const ActorKind = {
  None: 0,
  Fighter: 1,
  Dummy: 2,
  /** Gauntlet enemies and bosses (species says which). */
  Enemy: 3,
  /** Oil barrels: break on any hit and explode. */
  Barrel: 4,
} as const;

export type ActorKindId = (typeof ActorKind)[keyof typeof ActorKind];

/** What an actor is doing; drives timers, movement rules and presentation poses. */
export const Action = {
  Idle: 0,
  Attack: 1,
  Dash: 2,
  Stagger: 3,
  /** Casting a spell, weapon skill or ultimate (castSpell holds which). */
  Cast: 4,
  /** Holding a guard (Runeblade skill); the first ticks parry. */
  Guard: 5,
} as const;

export type ActionId = (typeof Action)[keyof typeof Action];

/** comboStep value meaning no combo is in progress. */
export const NO_COMBO = 255;

/** Team of Gauntlet enemies. */
export const TEAM_ENEMY = 254;

/** Team of training dummies and other neutral targets. */
export const TEAM_NEUTRAL = 255;

/** 32-bit words per actor in the "already hit by this swing" mask. */
const MASK_WORDS = 4;

export interface SpawnStats {
  readonly radius: number;
  readonly hp: number;
  readonly poise: number;
}

export class ActorStore {
  readonly capacity: number;
  /** One past the highest index ever used; loops stop here. */
  highWater = 0;

  readonly alive: Uint8Array;
  readonly kind: Uint8Array;
  readonly team: Uint8Array;
  /** Increments every time a slot is reused, so presentation can tell a new actor from an old one. */
  readonly generation: Uint16Array;
  readonly x: Float64Array;
  readonly y: Float64Array;
  /** Locomotion velocity. */
  readonly vx: Float64Array;
  readonly vy: Float64Array;
  /** Knockback velocity, decaying separately from locomotion. */
  readonly kvx: Float64Array;
  readonly kvy: Float64Array;
  readonly radius: Float64Array;
  /** Facing and aim, uint16 angle units. */
  readonly aim: Uint16Array;

  readonly hp: Float64Array;
  readonly maxHp: Float64Array;
  readonly poise: Float64Array;
  readonly maxPoise: Float64Array;
  /** Ticks since this actor was last hit (saturates at 65535). */
  readonly sinceHit: Uint16Array;

  readonly action: Uint8Array;
  /** Ticks spent in the current action. */
  readonly actionTick: Uint16Array;
  /** Combo step of the current or last attack (0-based), or NO_COMBO. */
  readonly comboStep: Uint8Array;
  /** Attack direction, fixed when the swing starts. */
  readonly actionAim: Uint16Array;
  readonly dashX: Float64Array;
  readonly dashY: Float64Array;
  /** Remaining invulnerability ticks. */
  readonly invulnerable: Uint16Array;
  /** Remaining dash cooldown ticks. */
  readonly dashCooldown: Uint16Array;
  /** Remaining hit-stop ticks for this actor (multiplayer hit-stop is local to the two actors). */
  readonly freeze: Uint16Array;
  /** Home position, for dummies that drift back after being knocked away. */
  readonly homeX: Float64Array;
  readonly homeY: Float64Array;
  /** Targets already hit by the current swing: MASK_WORDS 32-bit words per actor. */
  readonly hitMask: Uint32Array;
  /** Spell id of the current Cast action. */
  readonly castSpell: Uint8Array;

  // Status effects (SPEC §4.5): remaining ticks, 0 when absent.
  readonly burning: Uint16Array;
  readonly chilled: Uint16Array;
  readonly chillStacks: Uint8Array;
  readonly frozen: Uint16Array;
  readonly wet: Uint16Array;
  readonly oiled: Uint16Array;
  readonly rooted: Uint16Array;
  /** Shocked micro-stun ticks. */
  readonly stunned: Uint16Array;
  /** Shield points left, and ticks before the shield fades. */
  readonly shield: Float64Array;
  readonly shieldTicks: Uint16Array;
  /** Who set this actor burning, for ultimate-meter credit (-1 for nobody). */
  readonly burnSource: Int16Array;

  // Enemy brains (sim/systems/ai.ts).
  /** Species id (content/enemies). */
  readonly species: Uint8Array;
  readonly aiState: Uint8Array;
  /** Ticks in the current AI state. */
  readonly aiTimer: Uint16Array;
  /** Ticks before the next attack may start. */
  readonly aiCooldown: Uint16Array;
  /** Player slot being hunted, -1 for none. */
  readonly aiTarget: Int8Array;
  /** 1 while holding an attack token on aiTarget. */
  readonly hasToken: Uint8Array;
  /** Where the current attack lands (telegraph point). */
  readonly aiX: Float64Array;
  readonly aiY: Float64Array;
  /** Next waypoint of a planned path, and ticks before it is planned again. */
  readonly wayX: Float64Array;
  readonly wayY: Float64Array;
  readonly pathTimer: Uint8Array;
  /** Boss phase (0-2) and a counter of attacks in the phase. */
  readonly aiPhase: Uint8Array;
  readonly aiCount: Uint8Array;

  constructor(capacity: number) {
    if (capacity > MASK_WORDS * 32) throw new Error('actor capacity exceeds the hit mask');
    this.capacity = capacity;
    this.alive = new Uint8Array(capacity);
    this.kind = new Uint8Array(capacity);
    this.team = new Uint8Array(capacity);
    this.generation = new Uint16Array(capacity);
    this.x = new Float64Array(capacity);
    this.y = new Float64Array(capacity);
    this.vx = new Float64Array(capacity);
    this.vy = new Float64Array(capacity);
    this.kvx = new Float64Array(capacity);
    this.kvy = new Float64Array(capacity);
    this.radius = new Float64Array(capacity);
    this.aim = new Uint16Array(capacity);
    this.hp = new Float64Array(capacity);
    this.maxHp = new Float64Array(capacity);
    this.poise = new Float64Array(capacity);
    this.maxPoise = new Float64Array(capacity);
    this.sinceHit = new Uint16Array(capacity);
    this.action = new Uint8Array(capacity);
    this.actionTick = new Uint16Array(capacity);
    this.comboStep = new Uint8Array(capacity);
    this.actionAim = new Uint16Array(capacity);
    this.dashX = new Float64Array(capacity);
    this.dashY = new Float64Array(capacity);
    this.invulnerable = new Uint16Array(capacity);
    this.dashCooldown = new Uint16Array(capacity);
    this.freeze = new Uint16Array(capacity);
    this.homeX = new Float64Array(capacity);
    this.homeY = new Float64Array(capacity);
    this.hitMask = new Uint32Array(capacity * MASK_WORDS);
    this.castSpell = new Uint8Array(capacity);
    this.burning = new Uint16Array(capacity);
    this.chilled = new Uint16Array(capacity);
    this.chillStacks = new Uint8Array(capacity);
    this.frozen = new Uint16Array(capacity);
    this.wet = new Uint16Array(capacity);
    this.oiled = new Uint16Array(capacity);
    this.rooted = new Uint16Array(capacity);
    this.stunned = new Uint16Array(capacity);
    this.shield = new Float64Array(capacity);
    this.shieldTicks = new Uint16Array(capacity);
    this.burnSource = new Int16Array(capacity);
    this.species = new Uint8Array(capacity);
    this.aiState = new Uint8Array(capacity);
    this.aiTimer = new Uint16Array(capacity);
    this.aiCooldown = new Uint16Array(capacity);
    this.aiTarget = new Int8Array(capacity);
    this.hasToken = new Uint8Array(capacity);
    this.aiX = new Float64Array(capacity);
    this.aiY = new Float64Array(capacity);
    this.wayX = new Float64Array(capacity);
    this.wayY = new Float64Array(capacity);
    this.pathTimer = new Uint8Array(capacity);
    this.aiPhase = new Uint8Array(capacity);
    this.aiCount = new Uint8Array(capacity);
  }

  /** Removes every status effect from an actor. */
  clearStatuses(i: number): void {
    this.burning[i] = 0;
    this.chilled[i] = 0;
    this.chillStacks[i] = 0;
    this.frozen[i] = 0;
    this.wet[i] = 0;
    this.oiled[i] = 0;
    this.rooted[i] = 0;
    this.stunned[i] = 0;
    this.shield[i] = 0;
    this.shieldTicks[i] = 0;
    this.burnSource[i] = -1;
  }

  /** Frozen or stunned actors cannot act (SPEC §4.5). */
  disabled(i: number): boolean {
    return this.frozen[i] > 0 || this.stunned[i] > 0;
  }

  /** Takes the first free slot; returns its index, or -1 when the store is full. */
  spawn(kind: ActorKindId, team: number, x: number, y: number, stats: SpawnStats): number {
    for (let i = 0; i < this.capacity; i++) {
      if (this.alive[i] === 1) continue;
      this.alive[i] = 1;
      this.kind[i] = kind;
      this.team[i] = team;
      this.generation[i] = (this.generation[i] + 1) & 0xffff;
      this.x[i] = x;
      this.y[i] = y;
      this.homeX[i] = x;
      this.homeY[i] = y;
      this.vx[i] = 0;
      this.vy[i] = 0;
      this.kvx[i] = 0;
      this.kvy[i] = 0;
      this.radius[i] = stats.radius;
      this.aim[i] = 0;
      this.hp[i] = stats.hp;
      this.maxHp[i] = stats.hp;
      this.poise[i] = stats.poise;
      this.maxPoise[i] = stats.poise;
      this.sinceHit[i] = 0xffff;
      this.action[i] = Action.Idle;
      this.actionTick[i] = 0;
      this.comboStep[i] = NO_COMBO;
      this.actionAim[i] = 0;
      this.dashX[i] = 0;
      this.dashY[i] = 0;
      this.invulnerable[i] = 0;
      this.dashCooldown[i] = 0;
      this.freeze[i] = 0;
      this.castSpell[i] = 0;
      this.species[i] = 0;
      this.aiState[i] = 0;
      this.aiTimer[i] = 0;
      this.aiCooldown[i] = 0;
      this.aiTarget[i] = -1;
      this.hasToken[i] = 0;
      this.aiX[i] = x;
      this.aiY[i] = y;
      this.wayX[i] = x;
      this.wayY[i] = y;
      this.pathTimer[i] = 0;
      this.aiPhase[i] = 0;
      this.aiCount[i] = 0;
      this.clearStatuses(i);
      this.clearHitMask(i);
      if (i >= this.highWater) this.highWater = i + 1;
      return i;
    }
    return -1;
  }

  /** Frees a slot. Its data stays until the slot is reused. */
  despawn(index: number): void {
    this.alive[index] = 0;
    this.kind[index] = ActorKind.None;
  }

  /** Moves an actor into a new action, restarting its action timer. */
  setAction(index: number, action: ActionId): void {
    this.action[index] = action;
    this.actionTick[index] = 0;
  }

  clearHitMask(attacker: number): void {
    this.hitMask.fill(0, attacker * MASK_WORDS, attacker * MASK_WORDS + MASK_WORDS);
  }

  /** Marks `target` as hit by `attacker`'s current swing; returns false if it already was. */
  markHit(attacker: number, target: number): boolean {
    const word = attacker * MASK_WORDS + (target >>> 5);
    const bit = 1 << (target & 31);
    if ((this.hitMask[word] & bit) !== 0) return false;
    this.hitMask[word] |= bit;
    return true;
  }

  /** Byte views over every array, in a fixed order, for hashing and snapshots. */
  byteViews(): readonly Uint8Array[] {
    return [
      this.alive,
      this.kind,
      this.team,
      this.generation,
      this.x,
      this.y,
      this.vx,
      this.vy,
      this.kvx,
      this.kvy,
      this.radius,
      this.aim,
      this.hp,
      this.maxHp,
      this.poise,
      this.maxPoise,
      this.sinceHit,
      this.action,
      this.actionTick,
      this.comboStep,
      this.actionAim,
      this.dashX,
      this.dashY,
      this.invulnerable,
      this.dashCooldown,
      this.freeze,
      this.homeX,
      this.homeY,
      this.hitMask,
      this.castSpell,
      this.burning,
      this.chilled,
      this.chillStacks,
      this.frozen,
      this.wet,
      this.oiled,
      this.rooted,
      this.stunned,
      this.shield,
      this.shieldTicks,
      this.burnSource,
      this.species,
      this.aiState,
      this.aiTimer,
      this.aiCooldown,
      this.aiTarget,
      this.hasToken,
      this.aiX,
      this.aiY,
      this.wayX,
      this.wayY,
      this.pathTimer,
      this.aiPhase,
      this.aiCount,
    ].map((a) => new Uint8Array(a.buffer, a.byteOffset, a.byteLength));
  }
}
