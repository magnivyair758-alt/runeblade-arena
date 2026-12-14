/**
 * Drives a frame callback from requestAnimationFrame. Browser-only; the loop logic lives in loop.ts.
 */
export class RafDriver {
  private handle = 0;
  private active = false;
  private readonly frame: (now: number) => void;

  constructor(frame: (now: number) => void) {
    this.frame = frame;
  }

  get running(): boolean {
    return this.active;
  }

  start(): void {
    if (this.active) return;
    this.active = true;
    this.handle = requestAnimationFrame(this.tick);
  }

  stop(): void {
    if (!this.active) return;
    this.active = false;
    cancelAnimationFrame(this.handle);
  }

  private readonly tick = (now: number): void => {
    if (!this.active) return;
    this.handle = requestAnimationFrame(this.tick);
    this.frame(now);
  };
}
