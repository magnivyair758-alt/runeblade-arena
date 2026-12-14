import { describe, expect, it } from 'vitest';
import {
  Button,
  createInputFrame,
  INPUT_FRAME_BYTES,
  quantizeAimRadians,
  quantizeAxis,
  readInputFrame,
  writeInputFrame,
} from '../../src/core/inputFrame';

describe('InputFrame', () => {
  it('quantizes axes to int8 and clamps them', () => {
    expect(quantizeAxis(1)).toBe(127);
    expect(quantizeAxis(-1)).toBe(-127);
    expect(quantizeAxis(2)).toBe(127);
    expect(quantizeAxis(0.5)).toBe(64);
    expect(quantizeAxis(Number.NaN)).toBe(0);
  });

  it('quantizes aim to uint16 angle units', () => {
    expect(quantizeAimRadians(0)).toBe(0);
    expect(quantizeAimRadians(Math.PI / 2)).toBe(16384);
    expect(quantizeAimRadians(-Math.PI / 2)).toBe(49152);
    expect(quantizeAimRadians(2 * Math.PI)).toBe(0);
  });

  it('has unique button bits that fit in 16 bits', () => {
    const bits = Object.values(Button);
    expect(new Set(bits).size).toBe(bits.length);
    for (const bit of bits) expect(bit).toBeLessThan(1 << 16);
  });

  it('round-trips through the 6-byte network form', () => {
    const buffer = new DataView(new ArrayBuffer(INPUT_FRAME_BYTES * 2));
    const frame = createInputFrame();
    frame.moveX = -127;
    frame.moveY = 90;
    frame.aim = 54321;
    frame.buttons = Button.Attack | Button.Dash | Button.Emote;
    expect(writeInputFrame(buffer, INPUT_FRAME_BYTES, frame)).toBe(6);
    const out = readInputFrame(buffer, INPUT_FRAME_BYTES, 777, createInputFrame());
    expect(out).toEqual({ tick: 777, moveX: -127, moveY: 90, aim: 54321, buttons: frame.buttons });
  });
});
