// LE-272: the web trades tape follows the same rule as mobile's (LE-259); only the cap differs.
import { describe, expect, it } from 'vitest';
import typescript from 'typescript';
import { TRADES_CAP, mergeTrades } from './tape';

// Mobile's market.ts is read as text and transpiled here. A plain import (or `?raw`) makes vite read mobile's
// tsconfig, which extends expo's and is absent without mobile's node_modules; it would also make tsc check mobile's
// whole API client. market.ts has type-only imports (LE-259), so the transpiled code runs alone. The web package has
// no @types/node, hence the narrow local type for node:fs.
type Fs = { readFileSync(path: URL, encoding: 'utf8'): string };
const fs = (globalThis as unknown as { process: { getBuiltinModule(id: 'node:fs'): Fs } }).process.getBuiltinModule(
  'node:fs',
);
const mobileSource = fs.readFileSync(new URL('../../mobile/src/market.ts', import.meta.url), 'utf8');

function loadMobileMarket(): { mergeTrades: typeof mergeTrades } {
  const js = typescript.transpileModule(mobileSource, { compilerOptions: { module: typescript.ModuleKind.CommonJS } }).outputText;
  const exports = {} as { mergeTrades: typeof mergeTrades };
  new Function('exports', js)(exports);
  return exports;
}
const mobileMergeTrades = loadMobileMarket().mergeTrades;

type T = { id: number };
const ts = (...ids: number[]): T[] => ids.map((id) => ({ id }));
const ids = (xs: readonly T[]) => xs.map((x) => x.id);

describe('mergeTrades', () => {
  it('puts the newest first: the batch arrives oldest first and goes on top', () => {
    expect(ids(mergeTrades(ts(2, 1), ts(3, 4, 5), 40))).toEqual([5, 4, 3, 2, 1]);
  });

  it('an empty push keeps the tape as it was', () => {
    expect(ids(mergeTrades(ts(3, 2, 1), [], 40))).toEqual([3, 2, 1]);
    expect(mergeTrades<T>([], [], 40)).toEqual([]);
  });

  it('a push bigger than the cap keeps only the newest cap trades', () => {
    expect(ids(mergeTrades(ts(0), ts(1, 2, 3, 4, 5), 3))).toEqual([5, 4, 3]);
  });

  it('two pushes in a row stack newest first and stay within the cap', () => {
    const once = mergeTrades<T>([], ts(1, 2), 3);
    const twice = mergeTrades(once, ts(3, 4), 3);
    expect(ids(twice)).toEqual([4, 3, 2]);
  });

  it('changes neither input', () => {
    const prev = ts(2, 1);
    const incoming = ts(3, 4);
    mergeTrades(prev, incoming, 1);
    expect(ids(prev)).toEqual([2, 1]);
    expect(ids(incoming)).toEqual([3, 4]);
  });

  it('the web cap is 40 and is the default', () => {
    const many = ts(...Array.from({ length: 50 }, (_, i) => i));
    expect(TRADES_CAP).toBe(40);
    expect(mergeTrades([], many)).toHaveLength(40);
  });

  it('equals mobile mergeTrades with the same cap on random inputs (fixed seed)', () => {
    let seed = 272;
    const rnd = (n: number) => {
      seed = (seed * 1103515245 + 12345) % 2147483648;
      return seed % n;
    };
    let next = 0;
    const batch = () => ts(...Array.from({ length: rnd(30) }, () => next++));
    for (let i = 0; i < 300; i++) {
      const prev = batch();
      const incoming = batch();
      const cap = rnd(45);
      expect(mergeTrades(prev, incoming, cap)).toEqual(mobileMergeTrades(prev, incoming, cap));
    }
  });
});
