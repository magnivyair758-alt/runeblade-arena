/**
 * Pooled particles on a PixiJS ParticleContainer (SPEC §8.1): a fixed pool, recycled in place, so
 * emitting allocates nothing and the whole system draws in one call per blend mode. Scale, alpha
 * and colour follow simple curves over life, with drag, gravity, spin and velocity stretch.
 */

import { Particle, ParticleContainer, Rectangle, type Container, type Texture } from 'pixi.js';

export interface EmitOptions {
  texture: Texture;
  x: number;
  y: number;
  /** Direction in radians and the spread around it (full width). */
  angle: number;
  spread: number;
  speedMin: number;
  speedMax: number;
  lifeMin: number;
  lifeMax: number;
  scaleStart: number;
  scaleEnd: number;
  alpha: number;
  tint: number;
  /** Fraction of velocity lost per second. */
  drag: number;
  /** Downward acceleration, units/s². */
  gravity: number;
  /** Stretch along velocity: scaleX grows with speed (sparks). */
  stretch: number;
  /** Random spin, radians/s. */
  spin: number;
}

/** Defaults for emit(); callers override what they need. */
export function emitDefaults(texture: Texture): EmitOptions {
  return {
    texture,
    x: 0,
    y: 0,
    angle: 0,
    spread: Math.PI * 2,
    speedMin: 50,
    speedMax: 150,
    lifeMin: 0.3,
    lifeMax: 0.6,
    scaleStart: 1,
    scaleEnd: 0,
    alpha: 1,
    tint: 0xffffff,
    drag: 2,
    gravity: 0,
    stretch: 0,
    spin: 0,
  };
}

export class ParticleSystem {
  readonly container: ParticleContainer<Particle>;
  private readonly particles: Particle[] = [];
  private readonly vx: Float32Array;
  private readonly vy: Float32Array;
  private readonly life: Float32Array;
  private readonly maxLife: Float32Array;
  private readonly scale0: Float32Array;
  private readonly scale1: Float32Array;
  private readonly alpha0: Float32Array;
  private readonly drag: Float32Array;
  private readonly gravity: Float32Array;
  private readonly stretch: Float32Array;
  private readonly spin: Float32Array;
  private readonly free: Int32Array;
  private freeCount: number;
  private readonly live: Int32Array;
  private liveCount = 0;
  /** Particles currently alive. */
  get count(): number {
    return this.liveCount;
  }

  constructor(layer: Container, texture: Texture, capacity: number, blend: 'add' | 'normal') {
    this.container = new ParticleContainer<Particle>({
      texture,
      dynamicProperties: { position: true, rotation: true, vertex: true, color: true, uvs: true },
    });
    this.container.blendMode = blend;
    // Generous bounds: effects live inside the arena, which culling must never skip.
    this.container.boundsArea = new Rectangle(-1000, -1000, 6000, 4000);
    this.vx = new Float32Array(capacity);
    this.vy = new Float32Array(capacity);
    this.life = new Float32Array(capacity);
    this.maxLife = new Float32Array(capacity);
    this.scale0 = new Float32Array(capacity);
    this.scale1 = new Float32Array(capacity);
    this.alpha0 = new Float32Array(capacity);
    this.drag = new Float32Array(capacity);
    this.gravity = new Float32Array(capacity);
    this.stretch = new Float32Array(capacity);
    this.spin = new Float32Array(capacity);
    this.free = new Int32Array(capacity);
    this.live = new Int32Array(capacity);
    for (let i = 0; i < capacity; i++) {
      const p = new Particle({ texture, anchorX: 0.5, anchorY: 0.5, alpha: 0, x: -9999, y: -9999 });
      this.particles.push(p);
      this.free[i] = capacity - 1 - i;
    }
    this.freeCount = capacity;
    this.container.addParticle(...this.particles);
    layer.addChild(this.container);
  }

  /** Emits `count` particles; silently emits fewer when the pool is exhausted (budget). */
  emit(o: EmitOptions, count: number, random: () => number): void {
    for (let n = 0; n < count && this.freeCount > 0; n++) {
      const i = this.free[--this.freeCount];
      this.live[this.liveCount++] = i;
      const p = this.particles[i];
      const angle = o.angle + (random() - 0.5) * o.spread;
      const speed = o.speedMin + (o.speedMax - o.speedMin) * random();
      this.vx[i] = Math.cos(angle) * speed;
      this.vy[i] = Math.sin(angle) * speed;
      this.maxLife[i] = o.lifeMin + (o.lifeMax - o.lifeMin) * random();
      this.life[i] = 0;
      this.scale0[i] = o.scaleStart;
      this.scale1[i] = o.scaleEnd;
      this.alpha0[i] = o.alpha;
      this.drag[i] = o.drag;
      this.gravity[i] = o.gravity;
      this.stretch[i] = o.stretch;
      this.spin[i] = (random() - 0.5) * 2 * o.spin;
      p.texture = o.texture;
      p.tint = o.tint;
      p.x = o.x;
      p.y = o.y;
      p.rotation = o.stretch > 0 ? angle : random() * Math.PI * 2;
      p.alpha = o.alpha;
      p.scaleX = o.scaleStart;
      p.scaleY = o.scaleStart;
    }
  }

  update(dt: number): void {
    for (let k = this.liveCount - 1; k >= 0; k--) {
      const i = this.live[k];
      const p = this.particles[i];
      this.life[i] += dt;
      const t = this.life[i] / this.maxLife[i];
      if (t >= 1) {
        p.alpha = 0;
        p.x = -9999;
        this.free[this.freeCount++] = i;
        this.live[k] = this.live[--this.liveCount];
        continue;
      }
      const damp = Math.max(0, 1 - this.drag[i] * dt);
      this.vx[i] *= damp;
      this.vy[i] = this.vy[i] * damp + this.gravity[i] * dt;
      p.x += this.vx[i] * dt;
      p.y += this.vy[i] * dt;
      const s = this.scale0[i] + (this.scale1[i] - this.scale0[i]) * t;
      if (this.stretch[i] > 0) {
        const speed = Math.sqrt(this.vx[i] * this.vx[i] + this.vy[i] * this.vy[i]);
        p.rotation = Math.atan2(this.vy[i], this.vx[i]);
        p.scaleX = s * (1 + speed * this.stretch[i]);
        p.scaleY = s;
      } else {
        p.rotation += this.spin[i] * dt;
        p.scaleX = s;
        p.scaleY = s;
      }
      // Hold full brightness for the first third of life, then fade.
      p.alpha = this.alpha0[i] * (t < 0.33 ? 1 : 1 - (t - 0.33) / 0.67);
    }
  }
}
