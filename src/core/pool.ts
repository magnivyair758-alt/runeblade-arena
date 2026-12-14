/**
 * Object pool: reuses objects instead of allocating them during a match (SPEC §14.2 invariant 5).
 */
export class Pool<T> {
  private readonly items: T[] = [];
  private readonly create: () => T;
  private readonly reset: ((item: T) => void) | undefined;
  private created = 0;

  constructor(create: () => T, reset?: (item: T) => void, prefill = 0) {
    this.create = create;
    this.reset = reset;
    for (let i = 0; i < prefill; i++) {
      this.items.push(create());
      this.created++;
    }
  }

  /** Objects waiting in the pool. */
  get available(): number {
    return this.items.length;
  }

  /** Objects ever created by this pool. */
  get totalCreated(): number {
    return this.created;
  }

  /** Takes an object from the pool, creating one only when the pool is empty. */
  acquire(): T {
    const item = this.items.pop();
    if (item !== undefined) return item;
    this.created++;
    return this.create();
  }

  /** Returns an object to the pool after resetting it. */
  release(item: T): void {
    this.reset?.(item);
    this.items.push(item);
  }
}
