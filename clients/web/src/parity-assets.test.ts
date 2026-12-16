import { describe, expect, it } from 'vitest';
import { ASSET_SCALE, SPARK_SCALE, assetScale } from './assets';

// Mobile keeps its table in src/statement.ts (LE-250, DECISIONS.md); AUTO-20261216-2 moves it to src/assets.ts.
// Read as text, not imported: Vite would transform the file with mobile's tsconfig, which extends Expo's, and the
// web job has no mobile node_modules. The web tsconfig has no Node types, hence the narrow shim for `node:fs`.
type Fs = { readFileSync(path: URL, encoding: 'utf8'): string };
const nodeProcess = (globalThis as unknown as { process: { getBuiltinModule(id: 'node:fs'): Fs } }).process;
const mobileStatement = nodeProcess
  .getBuiltinModule('node:fs')
  .readFileSync(new URL('../../mobile/src/statement.ts', import.meta.url), 'utf8');

/** The `SCALE` object literal of the mobile file, as data: parsed into a plain record. */
function mobileTable(source: string): Record<string, number> {
  const m = /export const\s+SCALE\b[^=]*=\s*\{([^}]*)\}/.exec(source);
  if (!m) throw new Error('mobile SCALE table not found in clients/mobile/src/statement.ts');
  const table: Record<string, number> = {};
  for (const entry of m[1]!.split(',')) {
    if (!entry.trim()) continue;
    const [key, value] = entry.split(':').map((s) => s.trim().replace(/^['"]|['"]$/g, ''));
    table[key!] = Number(value);
  }
  return table;
}

describe('asset scale', () => {
  it('is the same table as the mobile client', () => {
    const mobile = mobileTable(mobileStatement);
    expect(Object.keys(mobile).length).toBeGreaterThan(0);
    expect(ASSET_SCALE).toEqual(mobile);
  });

  it('gives an unknown asset zero decimals', () => {
    expect(assetScale('GOLD')).toBe(0);
    expect(assetScale('')).toBe(0);
  });

  it('has SPARK at two decimals and the pieces whole', () => {
    expect(SPARK_SCALE).toBe(2);
    expect(assetScale('SILK')).toBe(0);
    expect(assetScale('AMBER')).toBe(0);
  });
});
