import { describe, expect, it } from 'vitest';
import { TUNING } from '../../src/content/tuning';
import { Button } from '../../src/core/inputFrame';
import { boundCodes, KEYBOARD_SOLO, PAD } from '../../src/input/bindings';
import { samplePad, type PadState } from '../../src/input/gamepad';
import { sampleKeyboard } from '../../src/input/keyboard';
import { TouchJoystick } from '../../src/input/touchJoystick';
import { applyRadialDeadZone, createDeviceSample } from '../../src/input/types';

function pad(
  axes: number[],
  pressed: number[] = [],
  values: Record<number, number> = {},
): PadState {
  return {
    axes,
    buttons: Array.from({ length: 17 }, (_, i) => {
      const value = values[i] ?? (pressed.includes(i) ? 1 : 0);
      return { pressed: value > 0, value };
    }),
  };
}

describe('keyboard', () => {
  it('maps WASD and arrows to a normalised move vector', () => {
    const out = createDeviceSample();
    sampleKeyboard(new Set(['KeyD']), KEYBOARD_SOLO, out);
    expect([out.moveX, out.moveY]).toEqual([1, 0]);
    sampleKeyboard(new Set(['KeyW', 'KeyA']), KEYBOARD_SOLO, out);
    expect(out.moveX).toBeCloseTo(-Math.SQRT1_2, 12);
    expect(out.moveY).toBeCloseTo(-Math.SQRT1_2, 12);
    sampleKeyboard(new Set(['ArrowDown']), KEYBOARD_SOLO, out);
    expect([out.moveX, out.moveY]).toEqual([0, 1]);
    sampleKeyboard(new Set(['KeyA', 'KeyD']), KEYBOARD_SOLO, out);
    expect([out.moveX, out.moveY]).toEqual([0, 0]);
  });

  it('maps action keys to button bits (SPEC §10.1)', () => {
    const out = createDeviceSample();
    sampleKeyboard(new Set(['Space', 'KeyQ', 'KeyF']), KEYBOARD_SOLO, out);
    expect(out.buttons).toBe(Button.Dash | Button.Spell1 | Button.Ultimate);
  });

  it('binds by physical key code so any layout works', () => {
    const codes = boundCodes(KEYBOARD_SOLO);
    for (const code of codes) expect(code).toMatch(/^(Key[A-Z]|Arrow\w+|Space|Tab|Escape)$/);
  });
});

describe('gamepad', () => {
  it('ignores sticks inside the dead zone', () => {
    const out = createDeviceSample();
    expect(samplePad(pad([0.1, -0.05, 0.1, 0.1]), TUNING.input, out)).toBe(false);
    expect([out.moveX, out.moveY]).toEqual([0, 0]);
    expect(out.hasAim).toBe(false);
  });

  it('rescales stick travel past the dead zone', () => {
    const out = createDeviceSample();
    samplePad(pad([1, 0]), TUNING.input, out);
    expect(out.moveX).toBeCloseTo(1, 12);
    samplePad(pad([0.575, 0]), TUNING.input, out);
    expect(out.moveX).toBeCloseTo(0.5, 12);
  });

  it('aims with the right stick past its threshold', () => {
    const out = createDeviceSample();
    expect(samplePad(pad([0, 0, 0, -0.8]), TUNING.input, out)).toBe(true);
    expect(out.hasAim).toBe(true);
    expect(out.aimY).toBeLessThan(0);
  });

  it('maps standard buttons per SPEC §10.2 with analog trigger thresholds', () => {
    const out = createDeviceSample();
    samplePad(
      pad([0, 0], [PAD.A, PAD.X, PAD.RB], { [PAD.RT]: 0.9, [PAD.LT]: 0.1 }),
      TUNING.input,
      out,
    );
    expect(out.buttons).toBe(Button.Dash | Button.Spell1 | Button.Ultimate | Button.Attack);
  });
});

describe('touch joystick', () => {
  const config = { radiusPx: 64, deadZone: 0.15, zone: 0.5 };

  it('appears only where a thumb lands in the left zone', () => {
    const stick = new TouchJoystick(config);
    expect(stick.down(1, 900, 300, 1000)).toBe(false);
    expect(stick.down(1, 200, 300, 1000)).toBe(true);
    expect([stick.originX, stick.originY]).toEqual([200, 300]);
  });

  it('reads direction and strength, clamped to the radius', () => {
    const stick = new TouchJoystick(config);
    stick.down(1, 200, 300, 1000);
    stick.move(1, 200 + 640, 300);
    expect(stick.valueX).toBeCloseTo(1, 12);
    expect(stick.knobX).toBe(264);
    stick.move(1, 200, 300 - 5);
    expect(stick.valueY).toBe(0);
  });

  it('never lets a second finger steal it', () => {
    const stick = new TouchJoystick(config);
    stick.down(1, 200, 300, 1000);
    expect(stick.down(2, 100, 100, 1000)).toBe(false);
    expect(stick.move(2, 400, 400)).toBe(false);
    expect(stick.up(2, 0)).toBe(false);
    expect(stick.active).toBe(true);
    expect(stick.up(1, 1234)).toBe(true);
    expect(stick.active).toBe(false);
    expect(stick.releasedAt).toBe(1234);
    expect([stick.valueX, stick.valueY]).toEqual([0, 0]);
  });
});

describe('radial dead zone', () => {
  it('keeps the direction and maps the edge of the dead zone to zero', () => {
    const out: [number, number] = [0, 0];
    applyRadialDeadZone(0.6, 0.8, 0.15, out);
    expect(Math.hypot(out[0], out[1])).toBeCloseTo(1, 12);
    expect(out[1] / out[0]).toBeCloseTo(0.8 / 0.6, 12);
    applyRadialDeadZone(0.15, 0, 0.15, out);
    expect(out).toEqual([0, 0]);
  });
});
