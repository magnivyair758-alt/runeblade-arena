/**
 * Frame timing statistics, published every half second. Read by the debug overlay now and by the
 * automatic quality scaler later (SPEC §8.2: frame time above 18 ms for 2 s lowers quality).
 */

const WINDOW_MS = 500;

export class FrameStats {
  /** Rendered frames per second. */
  fps = 0;
  frameMsAvg = 0;
  frameMsMax = 0;
  /** CPU milliseconds per simulation tick. */
  simMsAvg = 0;
  /** CPU milliseconds per rendered frame (scene update plus draw submission). */
  renderMsAvg = 0;
  ticksPerSecond = 0;
  /** Milliseconds of backlog dropped after stalls, total. */
  droppedMsTotal = 0;

  private windowStart = -1;
  private frames = 0;
  private frameMsSum = 0;
  private frameMsPeak = 0;
  private renderMsSum = 0;
  private ticks = 0;
  private simMsSum = 0;

  recordTick(simMs: number): void {
    this.ticks++;
    this.simMsSum += simMs;
  }

  recordFrame(now: number, frameMs: number, renderMs: number, droppedMs: number): void {
    if (this.windowStart < 0) this.windowStart = now;
    this.frames++;
    this.frameMsSum += frameMs;
    this.frameMsPeak = Math.max(this.frameMsPeak, frameMs);
    this.renderMsSum += renderMs;
    this.droppedMsTotal += droppedMs;
    const elapsed = now - this.windowStart;
    if (elapsed < WINDOW_MS) return;
    this.fps = (this.frames * 1000) / elapsed;
    this.frameMsAvg = this.frameMsSum / this.frames;
    this.frameMsMax = this.frameMsPeak;
    this.renderMsAvg = this.renderMsSum / this.frames;
    this.ticksPerSecond = (this.ticks * 1000) / elapsed;
    this.simMsAvg = this.ticks > 0 ? this.simMsSum / this.ticks : 0;
    this.windowStart = now;
    this.frames = 0;
    this.frameMsSum = 0;
    this.frameMsPeak = 0;
    this.renderMsSum = 0;
    this.ticks = 0;
    this.simMsSum = 0;
  }
}
