/**
 * Fighter locomotion: acceleration toward the stick direction, friction when idle, arena walls.
 * Numbers come from TUNING.fighter (SPEC Appendix A).
 */

import { AXIS_MAX, type InputFrame } from '../../core/inputFrame';
import { TUNING } from '../../content/tuning';
import type { World } from '../world';

/**
 * Applies one tick of movement to every player-controlled fighter.
 * @param inputs input per player slot; a missing input means "no input this tick".
 * @param dt seconds per tick.
 */
export function stepFighterMovement(
  world: World,
  inputs: readonly (InputFrame | undefined)[],
  dt: number,
): void {
  const a = world.actors;
  const { moveSpeed, acceleration, friction } = TUNING.fighter;
  const width = world.arena.width;
  const height = world.arena.height;

  for (let slot = 0; slot < world.playerActor.length; slot++) {
    const i = world.playerActor[slot];
    if (i < 0 || a.alive[i] !== 1) continue;
    const input = inputs[slot];

    let vx = a.vx[i];
    let vy = a.vy[i];
    let mx = input ? input.moveX / AXIS_MAX : 0;
    let my = input ? input.moveY / AXIS_MAX : 0;
    const mag = Math.sqrt(mx * mx + my * my);

    if (mag > 0) {
      if (mag > 1) {
        mx /= mag;
        my /= mag;
      }
      // Steer the velocity toward the target velocity, limited by acceleration.
      const dx = mx * moveSpeed - vx;
      const dy = my * moveSpeed - vy;
      const dlen = Math.sqrt(dx * dx + dy * dy);
      const maxDelta = acceleration * dt;
      if (dlen <= maxDelta) {
        vx += dx;
        vy += dy;
      } else {
        vx += (dx / dlen) * maxDelta;
        vy += (dy / dlen) * maxDelta;
      }
    } else {
      const speed = Math.sqrt(vx * vx + vy * vy);
      const drop = friction * dt;
      if (speed <= drop) {
        vx = 0;
        vy = 0;
      } else {
        const k = (speed - drop) / speed;
        vx *= k;
        vy *= k;
      }
    }

    // Integrate, then keep the fighter's circle inside the arena; walls absorb the velocity into them.
    const r = a.radius[i];
    let x = a.x[i] + vx * dt;
    let y = a.y[i] + vy * dt;
    if (x < r) {
      x = r;
      if (vx < 0) vx = 0;
    } else if (x > width - r) {
      x = width - r;
      if (vx > 0) vx = 0;
    }
    if (y < r) {
      y = r;
      if (vy < 0) vy = 0;
    } else if (y > height - r) {
      y = height - r;
      if (vy > 0) vy = 0;
    }

    a.x[i] = x;
    a.y[i] = y;
    a.vx[i] = vx;
    a.vy[i] = vy;
    if (input) a.aim[i] = input.aim & 0xffff;
  }
}
