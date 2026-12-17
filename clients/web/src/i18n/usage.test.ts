import { describe, expect, it } from 'vitest';
import ru from './ru.json';

// ADR-0014: every key the code asks for with a literal t('…') exists in the catalogue (ru is the fallback;
// keys.test.ts keeps en in step with ru). Sources are read through Vite, not fs: web tests have no Node types.
const sources = import.meta.glob<string>(
  ['../**/*.ts', '../**/*.tsx', '!../**/*.test.ts', '!../**/*.test.tsx', '!../api/schema.d.ts'],
  { query: '?raw', import: 'default', eager: true },
);

function keys(o: object, prefix = ''): string[] {
  return Object.entries(o).flatMap(([k, v]) =>
    typeof v === 'object' && v !== null ? keys(v, `${prefix}${k}.`) : [`${prefix}${k}`],
  );
}

describe('i18n keys used in the code', () => {
  it('reads the source files', () => {
    expect(Object.keys(sources).length).toBeGreaterThan(5);
    expect(Object.keys(sources).some((f) => f.endsWith('schema.d.ts') || f.includes('.test.'))).toBe(false);
  });

  it("every t('…') literal exists in the catalogue", () => {
    const known = new Set(keys(ru));
    const missing: string[] = [];
    for (const [file, text] of Object.entries(sources)) {
      for (const m of text.matchAll(/\bt\(\s*(['"])([a-zA-Z0-9_.-]+)\1/g)) {
        const key = m[2]!;
        if (!known.has(key)) missing.push(`${file}: ${key}`);
      }
    }
    expect(missing).toEqual([]);
  });
});
