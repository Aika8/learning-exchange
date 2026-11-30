import { test } from 'node:test';
import assert from 'node:assert/strict';
import { rowOpacity, star, status } from '../src/achievements.ts';

const ach = (o) => ({ unlocked: false, at: null, progress: 0, target: 5, ...o });

test('star: filled and green when unlocked, empty and grey when locked', () => {
  assert.deepEqual(star(ach({ unlocked: true, at: 1 })), { glyph: '★', tone: 'positive' });
  assert.deepEqual(star(ach({})), { glyph: '☆', tone: 'textSecondary' });
});

test('a locked achievement is dimmed', () => {
  assert.equal(rowOpacity(ach({ unlocked: true })), 1);
  assert.equal(rowOpacity(ach({})), 0.55);
});

test('caption: the unlock time when known, else progress/target as the server counts it', () => {
  assert.deepEqual(status(ach({ unlocked: true, at: 1_700_000_000_000, progress: 5 })), { kind: 'date', at: 1_700_000_000_000 });
  assert.deepEqual(status(ach({ unlocked: true, at: 0, progress: 1, target: 1 })), { kind: 'date', at: 0 });
  assert.deepEqual(status(ach({ progress: 3 })), { kind: 'progress', text: '3/5' });
  assert.deepEqual(status(ach({ progress: 0, target: 1 })), { kind: 'progress', text: '0/1' });
});

test('caption: unlocked without a time falls back to progress', () => {
  assert.deepEqual(status(ach({ unlocked: true, at: null, progress: 1, target: 1 })), { kind: 'progress', text: '1/1' });
  assert.deepEqual(status({ unlocked: true, progress: 2, target: 2 }), { kind: 'progress', text: '2/2' });
});
