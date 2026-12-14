/**
 * Screen shake with the trauma model (SPEC §8.1): trauma in [0, 1] decays at 1.6 per second; the
 * offset is maxOffset x trauma², driven by smooth 1D gradient noise, with up to 1.5 degrees of
 * roll. Also the +4% zoom punch on heavy hits. Presentation only.
 */

import { Rng } from '../core/rng';

const DECAY_PER_S = 1.6;
const MAX_OFFSET = 16;
const MAX_ROLL = (1.5 * Math.PI) / 180;
const FREQUENCY = 22;
const PERIOD = 256;

/** Smooth 1D gradient noise in about [-1, 1], periodic every 256 units. */
class Noise1D {
  private readonly gradients = new Float32Array(PERIOD);

  constructor(seed: number) {
    const rng = new Rng(seed);
    for (let i = 0; i < PERIOD; i++) this.gradients[i] = rng.float() * 2 - 1;
  }

  at(x: number): number {
    const i0 = Math.floor(x);
    const t = x - i0;
    const g0 = this.gradients[i0 & (PERIOD - 1)];
    const g1 = this.gradients[(i0 + 1) & (PERIOD - 1)];
    const fade = t * t * t * (t * (t * 6 - 15) + 10);
    return 2 * (g0 * t + (g1 * (t - 1) - g0 * t) * fade);
  }
}

export class Shake {
  trauma = 0;
  /** Accessibility slider and local-multiplayer reduction, 0..1. */
  strength = 1;
  offsetX = 0;
  offsetY = 0;
  roll = 0;
  /** Extra zoom from heavy hits (0.04 = +4%). */
  zoom = 0;
  private zoomVelocity = 0;
  private time = 0;
  private readonly nx = new Noise1D(0x51a);
  private readonly ny = new Noise1D(0x51b);
  private readonly nr = new Noise1D(0x51c);

  add(amount: number): void {
    this.trauma = Math.min(1, this.trauma + amount);
  }

  punch(amount: number): void {
    this.zoom = Math.max(this.zoom, amount);
  }

  update(dt: number): void {
    this.time += dt;
    this.trauma = Math.max(0, this.trauma - DECAY_PER_S * dt);
    const k = this.trauma * this.trauma * this.strength;
    const t = this.time * FREQUENCY;
    this.offsetX = MAX_OFFSET * k * this.nx.at(t);
    this.offsetY = MAX_OFFSET * k * this.ny.at(t + 37);
    this.roll = MAX_ROLL * k * this.nr.at(t + 91);
    // The zoom punch springs back critically damped.
    const omega = 18;
    const accel = -omega * omega * this.zoom - 2 * omega * this.zoomVelocity;
    this.zoomVelocity += accel * dt;
    this.zoom = Math.max(0, this.zoom + this.zoomVelocity * dt);
  }
}
