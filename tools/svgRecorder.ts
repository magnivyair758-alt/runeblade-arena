/**
 * Build-time stand-in for a canvas: records the rune drawing calls as SVG paths, so icons come
 * from exactly the code that draws the runes in game (SPEC §7.6).
 */

import type { RuneCanvas } from '../src/render/bake/runes.ts';

interface State {
  a: number;
  b: number;
  c: number;
  d: number;
  e: number;
  f: number;
  strokeStyle: string;
  lineWidth: number;
  lineCap: CanvasLineCap;
  lineJoin: CanvasLineJoin;
}

/** Only flat colours are recordable; gradients and patterns fall back to black. */
function colour(style: string | CanvasGradient | CanvasPattern): string {
  return typeof style === 'string' ? style : '#000';
}

function fmt(n: number): string {
  return String(Math.round(n * 100) / 100);
}

export class SvgRecorder implements RuneCanvas {
  strokeStyle: string | CanvasGradient | CanvasPattern = '#000';
  lineWidth = 1;
  lineCap: CanvasLineCap = 'butt';
  lineJoin: CanvasLineJoin = 'miter';
  private m = { a: 1, b: 0, c: 0, d: 1, e: 0, f: 0 };
  private readonly stack: State[] = [];
  private path = '';
  private readonly out: string[] = [];

  save(): void {
    this.stack.push({
      ...this.m,
      strokeStyle: colour(this.strokeStyle),
      lineWidth: this.lineWidth,
      lineCap: this.lineCap,
      lineJoin: this.lineJoin,
    });
  }

  restore(): void {
    const s = this.stack.pop();
    if (!s) return;
    this.m = { a: s.a, b: s.b, c: s.c, d: s.d, e: s.e, f: s.f };
    this.strokeStyle = s.strokeStyle;
    this.lineWidth = s.lineWidth;
    this.lineCap = s.lineCap;
    this.lineJoin = s.lineJoin;
  }

  translate(x: number, y: number): void {
    const m = this.m;
    m.e += m.a * x + m.c * y;
    m.f += m.b * x + m.d * y;
  }

  rotate(angle: number): void {
    const cos = Math.cos(angle);
    const sin = Math.sin(angle);
    const { a, b, c, d } = this.m;
    this.m.a = a * cos + c * sin;
    this.m.b = b * cos + d * sin;
    this.m.c = c * cos - a * sin;
    this.m.d = d * cos - b * sin;
  }

  beginPath(): void {
    this.path = '';
  }

  moveTo(x: number, y: number): void {
    const [px, py] = this.apply(x, y);
    this.path += `M${fmt(px)} ${fmt(py)}`;
  }

  lineTo(x: number, y: number): void {
    const [px, py] = this.apply(x, y);
    this.path += `L${fmt(px)} ${fmt(py)}`;
  }

  /** Circular arcs only (the rune code never scales non-uniformly). */
  arc(x: number, y: number, radius: number, start: number, end: number): void {
    const scale = Math.hypot(this.m.a, this.m.b);
    const r = radius * scale;
    const turn = Math.atan2(this.m.b, this.m.a);
    const [cx, cy] = this.apply(x, y);
    const a0 = start + turn;
    const sweep = end - start;
    const point = (a: number): string =>
      `${fmt(cx + Math.cos(a) * r)} ${fmt(cy + Math.sin(a) * r)}`;
    if (Math.abs(sweep) >= Math.PI * 2 - 1e-9) {
      this.path += `M${point(a0)}A${fmt(r)} ${fmt(r)} 0 1 1 ${point(a0 + Math.PI)}A${fmt(r)} ${fmt(r)} 0 1 1 ${point(a0)}`;
      return;
    }
    const large = Math.abs(sweep) > Math.PI ? 1 : 0;
    this.path += `${this.path ? 'L' : 'M'}${point(a0)}A${fmt(r)} ${fmt(r)} 0 ${large} 1 ${point(a0 + sweep)}`;
  }

  stroke(): void {
    if (!this.path) return;
    const width = this.lineWidth * Math.hypot(this.m.a, this.m.b);
    this.out.push(
      `<path d="${this.path}" fill="none" stroke="${colour(this.strokeStyle)}" stroke-width="${fmt(width)}" stroke-linecap="${this.lineCap}" stroke-linejoin="${this.lineJoin}"/>`,
    );
  }

  /** The recorded strokes as SVG elements. */
  toSvgElements(): string {
    return this.out.join('');
  }

  private apply(x: number, y: number): [number, number] {
    const m = this.m;
    return [m.a * x + m.c * y + m.e, m.b * x + m.d * y + m.f];
  }
}
