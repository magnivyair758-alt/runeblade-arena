import { describe, expect, it } from 'vitest';
import { Button } from '../../src/core/inputFrame';
import { assistedAim, createAimTargets } from '../../src/input/aimAssist';
import { TouchButtons } from '../../src/input/touchButtons';

describe('TouchButtons', () => {
  const make = (): TouchButtons => {
    const b = new TouchButtons();
    b.layout(800, 400, 30, 10);
    return b;
  };

  it('sits in the bottom-right corner, clear of the safe-area insets', () => {
    const b = make();
    expect(b.attack.x + b.attack.r).toBeLessThanOrEqual(800 - 30);
    expect(b.attack.y + b.attack.r).toBeLessThanOrEqual(400 - 10);
    expect(b.dash.x).toBeLessThan(b.attack.x - b.attack.r);
  });

  it('presses, reports bits and releases by pointer', () => {
    const b = make();
    expect(b.down(1, b.attack.x, b.attack.y)).toBe(true);
    expect(b.down(2, b.dash.x, b.dash.y)).toBe(true);
    expect(b.bits()).toBe(Button.Attack | Button.Dash);
    expect(b.up(1)).toBe(true);
    expect(b.bits()).toBe(Button.Dash);
    expect(b.up(7)).toBe(false);
    b.cancel();
    expect(b.bits()).toBe(0);
  });

  it('ignores touches away from the buttons', () => {
    const b = make();
    expect(b.down(1, 100, 100)).toBe(false);
    expect(b.bits()).toBe(0);
  });

  it('switches Attack to manual aim after a short drag', () => {
    const b = make();
    b.down(1, b.attack.x, b.attack.y);
    b.move(1, b.attack.x + 5, b.attack.y);
    expect(Number.isNaN(b.dragAim)).toBe(true);
    b.move(1, b.attack.x, b.attack.y - 40);
    expect(b.dragAim).toBeCloseTo(-Math.PI / 2, 5);
    b.up(1);
    expect(Number.isNaN(b.dragAim)).toBe(true);
  });
});

describe('assistedAim', () => {
  const targets = createAimTargets(4);
  targets.x = 0;
  targets.y = 0;
  const set = (points: [number, number][]): void => {
    targets.count = points.length;
    points.forEach(([x, y], k) => {
      targets.xs[k] = x;
      targets.ys[k] = y;
    });
  };
  const deg = Math.PI / 180;

  it('snaps to the nearest target inside the cone', () => {
    set([
      [300, 20],
      [150, -10],
    ]);
    expect(assistedAim(targets, 0, 70 * deg, 460)).toBeCloseTo(Math.atan2(-10, 150), 6);
  });

  it('returns NaN outside the cone or the range', () => {
    set([[0, 200]]);
    expect(Number.isNaN(assistedAim(targets, 0, 70 * deg, 460))).toBe(true);
    set([[600, 0]]);
    expect(Number.isNaN(assistedAim(targets, 0, 70 * deg, 460))).toBe(true);
  });

  it('handles the wrap-around at plus and minus pi', () => {
    set([[-200, 5]]);
    expect(assistedAim(targets, -Math.PI + 0.01, 12 * deg, 460)).toBeCloseTo(
      Math.atan2(5, -200),
      6,
    );
  });
});

describe('touch spell buttons (SPEC §10.3)', () => {
  const make = (): TouchButtons => {
    const b = new TouchButtons();
    b.layout(915, 412, 0, 0);
    return b;
  };

  it('do not overlap each other or the attack, dash and ultimate buttons', () => {
    const b = make();
    const all = [b.attack, b.dash, b.ultimate, ...b.spells];
    for (let i = 0; i < all.length; i++) {
      for (let j = i + 1; j < all.length; j++) {
        const d = Math.hypot(all[i].x - all[j].x, all[i].y - all[j].y);
        expect(d).toBeGreaterThan(all[i].r + all[j].r);
      }
    }
    for (const s of all) expect(s.y - s.r).toBeGreaterThan(0);
  });

  it('a tap casts on release with auto-aim', () => {
    const b = make();
    const s = b.spells[1];
    b.down(5, s.x, s.y);
    expect(b.bits() & Button.Spell2).toBe(0);
    b.up(5);
    expect(b.bits() & Button.Spell2).toBe(Button.Spell2);
    expect(Number.isNaN(b.takeSpellRelease())).toBe(true);
    expect(b.bits() & Button.Spell2).toBe(0);
  });

  it('a drag aims the spell and casts toward the drag on release', () => {
    const b = make();
    const s = b.spells[0];
    b.down(5, s.x, s.y);
    b.move(5, s.x - 60, s.y);
    expect(b.aimingSpell).toBe(0);
    expect(b.spellAim).toBeCloseTo(Math.PI, 5);
    b.up(5);
    expect(b.bits() & Button.Spell1).toBe(Button.Spell1);
    expect(b.takeSpellRelease()).toBeCloseTo(Math.PI, 5);
  });

  it('releasing over the cancel zone cancels the spell', () => {
    const b = make();
    const s = b.spells[2];
    b.down(5, s.x, s.y);
    b.move(5, b.cancelZone.x, b.cancelZone.y);
    expect(b.cancelHover).toBe(true);
    b.up(5);
    expect(b.bits()).toBe(0);
    expect(b.aimingSpell).toBe(-1);
  });

  it('the ultimate is held like a button', () => {
    const b = make();
    b.down(9, b.ultimate.x, b.ultimate.y);
    expect(b.bits() & Button.Ultimate).toBe(Button.Ultimate);
    b.up(9);
    expect(b.bits()).toBe(0);
  });
});
