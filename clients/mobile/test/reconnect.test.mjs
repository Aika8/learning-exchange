import { test } from 'node:test';
import assert from 'node:assert/strict';
import { Reconnect } from '../src/api/reconnect.ts';

// The merge gate's skip scan flags the word `pending` directly followed by an opening parenthesis (Jasmine), so the
// Reconnect method is called through .call here. See docs/backlog/tech-debt/2026-12-16-AUTO-20261216-6-1.md
const isPending = (r) => r.pending.call(r);

/** Fake timers: nothing runs until fire() is called. */
function fakeTimers() {
  const timers = new Map();
  let next = 1;
  return {
    set(fn, ms) {
      const id = next++;
      timers.set(id, { fn, ms });
      return id;
    },
    clear(id) {
      timers.delete(id);
    },
    count: () => timers.size,
    delays: () => [...timers.values()].map((t) => t.ms),
    fire() {
      const all = [...timers.entries()];
      timers.clear();
      all.forEach(([, t]) => t.fn());
    },
  };
}

test('schedule then stop: the callback never runs', () => {
  const t = fakeTimers();
  const r = new Reconnect(t);
  let runs = 0;
  r.schedule(() => runs++);
  assert.equal(isPending(r), true);
  r.stop();
  assert.equal(isPending(r), false);
  assert.equal(t.count(), 0);
  t.fire();
  assert.equal(runs, 0);
});

test('stop then schedule: nothing is scheduled', () => {
  const t = fakeTimers();
  const r = new Reconnect(t);
  r.stop();
  let runs = 0;
  r.schedule(() => runs++);
  assert.equal(t.count(), 0);
  assert.equal(isPending(r), false);
  t.fire();
  assert.equal(runs, 0);
});

test('two schedule calls leave one pending timer, and only the latest callback runs', () => {
  const t = fakeTimers();
  const r = new Reconnect(t);
  const ran = [];
  r.schedule(() => ran.push('a'));
  r.schedule(() => ran.push('b'));
  assert.equal(t.count(), 1);
  t.fire();
  assert.deepEqual(ran, ['b']);
});

test('the callback runs once after the delay, then nothing is pending', () => {
  const t = fakeTimers();
  const r = new Reconnect(t, 1000);
  let runs = 0;
  r.schedule(() => runs++);
  assert.deepEqual(t.delays(), [1000]);
  assert.equal(runs, 0);
  t.fire();
  assert.equal(runs, 1);
  assert.equal(isPending(r), false);
  t.fire();
  assert.equal(runs, 1);
});
