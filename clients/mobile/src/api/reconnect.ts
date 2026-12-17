/**
 * One pending reconnect at a time, and none after stop(). MarketSocket schedules a reopen when the socket drops;
 * close() (logout, token change) stops it so a timer already pending never opens a socket under the old token.
 * The timers are passed in so tests can drive them without waiting.
 */
export type Timers = { set(fn: () => void, ms: number): unknown; clear(id: unknown): void };

export class Reconnect {
  private readonly timers: Timers;
  private readonly delayMs: number;
  private id: unknown = null;
  private stopped = false;

  constructor(timers: Timers, delayMs = 1000) {
    this.timers = timers;
    this.delayMs = delayMs;
  }

  /** Runs `fn` after the delay, replacing a pending one. Does nothing after stop(). */
  schedule(fn: () => void): void {
    if (this.stopped) return;
    this.cancel();
    this.id = this.timers.set(() => {
      this.id = null;
      fn();
    }, this.delayMs);
  }

  /** Clears the pending timer; every later schedule() is a no-op. */
  stop(): void {
    this.stopped = true;
    this.cancel();
  }

  pending(): boolean {
    return this.id !== null;
  }

  private cancel(): void {
    if (this.id !== null) {
      this.timers.clear(this.id);
      this.id = null;
    }
  }
}
