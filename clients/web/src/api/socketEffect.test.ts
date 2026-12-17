import { describe, expect, it } from 'vitest';
import { socketEffect } from './socketEffect';

class FakeSocket {
  closed = false;
  constructor(readonly token: string) {}
  close() {
    this.closed = true;
  }
}

function harness() {
  const made: FakeSocket[] = [];
  let held: FakeSocket | null | undefined;
  const make = (t: string) => {
    const s = new FakeSocket(t);
    made.push(s);
    return s;
  };
  const hold = (s: FakeSocket | null) => {
    held = s;
  };
  return { made, make, hold, held: () => held };
}

describe('socketEffect', () => {
  it('ends holding an open socket after StrictMode runs setup, cleanup, setup with the same token', () => {
    const h = harness();
    const cleanup1 = socketEffect('tok', h.make, h.hold);
    cleanup1();
    socketEffect('tok', h.make, h.hold);
    expect(h.made).toHaveLength(2);
    expect(h.made[0]?.closed).toBe(true);
    expect(h.held()).toBe(h.made[1]);
    expect(h.made[1]?.closed).toBe(false);
    expect(h.made[1]?.token).toBe('tok');
  });

  it('closes the old socket and holds a new one when the token changes', () => {
    const h = harness();
    const cleanup = socketEffect('a', h.make, h.hold);
    const first = h.held();
    cleanup();
    socketEffect('b', h.make, h.hold);
    expect(first?.closed).toBe(true);
    expect(h.held()).not.toBe(first);
    expect(h.held()?.token).toBe('b');
    expect(h.held()?.closed).toBe(false);
  });

  it('holds null and makes nothing without a token', () => {
    const h = harness();
    const cleanup = socketEffect(null, h.make, h.hold);
    expect(h.held()).toBeNull();
    expect(h.made).toHaveLength(0);
    cleanup();
    expect(h.held()).toBeNull();
  });

  it('holds null after the cleanup of a socket (logout)', () => {
    const h = harness();
    const cleanup = socketEffect('tok', h.make, h.hold);
    cleanup();
    expect(h.held()).toBeNull();
    socketEffect(null, h.make, h.hold);
    expect(h.held()).toBeNull();
    expect(h.made[0]?.closed).toBe(true);
  });
});
