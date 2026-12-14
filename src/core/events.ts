/**
 * Typed publish/subscribe bus. Presentation code (render, audio, haptics, UI) subscribes to events;
 * nothing that subscribes may change simulation state (SPEC §14.2 invariant 3).
 *
 * Handler lists are copied only when a handler is added or removed, so emit() never allocates.
 */

type Handler<T> = (payload: T) => void;

export class EventBus<Events extends object> {
  private readonly handlers = new Map<keyof Events, readonly Handler<never>[]>();

  /** Subscribes to an event type; returns a function that unsubscribes. */
  on<K extends keyof Events>(type: K, handler: Handler<Events[K]>): () => void {
    const list = this.handlers.get(type) ?? [];
    this.handlers.set(type, [...list, handler]);
    return () => {
      this.off(type, handler);
    };
  }

  off<K extends keyof Events>(type: K, handler: Handler<Events[K]>): void {
    const list = this.handlers.get(type);
    if (!list) return;
    this.handlers.set(
      type,
      list.filter((h) => h !== (handler as Handler<never>)),
    );
  }

  emit<K extends keyof Events>(type: K, payload: Events[K]): void {
    const list = this.handlers.get(type) as readonly Handler<Events[K]>[] | undefined;
    if (!list) return;
    for (const handler of list) handler(payload);
  }

  /** Number of handlers for a type (for tests and leak checks). */
  count(type: keyof Events): number {
    return this.handlers.get(type)?.length ?? 0;
  }
}
