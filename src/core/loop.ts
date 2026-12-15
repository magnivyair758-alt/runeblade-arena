/**
 * Fixed-timestep game loop with an accumulator (SPEC §14.2 invariant 2).
 *
 * The simulation always advances in whole ticks of `stepMs`; rendering happens once per displayed
 * frame and interpolates with `alpha`, the fraction of the next tick already elapsed. After a stall
 * the loop catches up at most `maxCatchUpTicks` ticks and drops the rest of the backlog.
 *
 * The loop is pure: it receives timestamps from outside (requestAnimationFrame or a test), so it runs
 * the same way in a browser, in Node tests and under a frozen dev clock.
 */

export interface FixedStepLoopOptions {
  /** Milliseconds per simulation tick (1000 / 60). */
  readonly stepMs: number;
  /** Ticks to run at most in one frame after a stall. */
  readonly maxCatchUpTicks: number;
  /** Runs one simulation tick. */
  readonly onTick: () => void;
  /** Draws a frame. `alpha` is in [0, 1). */
  readonly onRender: (alpha: number, frameMs: number, now: number) => void;
}

/** What one call to advance() did. Reused between calls: copy fields you keep. */
export interface FrameReport {
  /** False when the frame was skipped by the frame-rate cap. */
  rendered: boolean;
  /** Simulation ticks run in this frame. */
  ticks: number;
  /** Milliseconds of backlog dropped after a stall. */
  droppedMs: number;
  /** Milliseconds since the previous rendered frame. */
  frameMs: number;
}

/** Frames arriving this much earlier than the cap allows are still drawn (display timing jitter). */
const CAP_TOLERANCE_MS = 1.5;
/** Timestamps closer than this to a whole tick count as a whole tick. */
const TICK_EPSILON_MS = 1e-6;

export class FixedStepLoop {
  /** 0 = no cap; otherwise the highest rendered frame rate. */
  maxFps = 0;
  /** Simulation speed multiplier: 1 normal, 0.25 slow motion, 0.7-1 accessibility game speed. */
  timeScale = 1;

  private readonly options: FixedStepLoopOptions;
  private accumulator = 0;
  private lastFrameTime: number | null = null;
  private nextFrameDue = 0;
  private readonly report: FrameReport = { rendered: false, ticks: 0, droppedMs: 0, frameMs: 0 };

  constructor(options: FixedStepLoopOptions) {
    this.options = options;
  }

  /** What the current or latest advance() did; filled before onRender runs. */
  get lastReport(): Readonly<FrameReport> {
    return this.report;
  }

  /** Fraction of the next tick already elapsed. */
  get alpha(): number {
    return this.accumulator / this.options.stepMs;
  }

  /** Test hooks turn rendering off to fast-forward the simulation. */
  renderEnabled = true;

  /** Forgets elapsed time, e.g. after the page was hidden; the next advance() only starts timing. */
  reset(): void {
    this.lastFrameTime = null;
    this.accumulator = 0;
  }

  /** Advances to time `now` in milliseconds: runs due ticks, then renders once. */
  advance(now: number): FrameReport {
    const report = this.report;
    report.rendered = false;
    report.ticks = 0;
    report.droppedMs = 0;
    report.frameMs = 0;

    if (this.lastFrameTime === null) {
      this.lastFrameTime = now;
      this.nextFrameDue = now;
    }

    if (this.maxFps > 0) {
      if (now < this.nextFrameDue - CAP_TOLERANCE_MS) return report;
      const interval = 1000 / this.maxFps;
      this.nextFrameDue += interval;
      // Fell far behind (slow device, stall): resynchronise instead of rendering a burst of frames.
      if (now - this.nextFrameDue > interval) this.nextFrameDue = now + interval;
    }

    const frameMs = Math.max(0, now - this.lastFrameTime);
    this.lastFrameTime = now;
    report.frameMs = frameMs;

    const { stepMs, maxCatchUpTicks, onTick } = this.options;
    this.accumulator += frameMs * this.timeScale;
    // The epsilon absorbs floating-point drift in timestamps so a 60 Hz display gets exactly one
    // tick per frame instead of an occasional 0-then-2 pattern.
    while (this.accumulator + TICK_EPSILON_MS >= stepMs && report.ticks < maxCatchUpTicks) {
      onTick();
      this.accumulator = Math.max(0, this.accumulator - stepMs);
      report.ticks++;
    }
    if (this.accumulator >= stepMs) {
      // Keep the fractional part so interpolation stays smooth, drop whole ticks of backlog.
      const kept = this.accumulator % stepMs;
      report.droppedMs = this.accumulator - kept;
      this.accumulator = kept;
    }

    if (!this.renderEnabled) return report;
    this.options.onRender(this.accumulator / stepMs, frameMs, now);
    report.rendered = true;
    return report;
  }
}
