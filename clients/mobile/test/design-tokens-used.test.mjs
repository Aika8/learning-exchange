import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, readdirSync } from 'node:fs';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';

// ADR-0044: the look comes from the design tokens (src/theme) through the components in src/components/ui.tsx.
const src = fileURLToPath(new URL('../src/', import.meta.url));
const tsx = (dir) =>
  readdirSync(join(src, dir), { withFileTypes: true }).flatMap((e) =>
    e.isDirectory() ? tsx(join(dir, e.name)) : e.name.endsWith('.tsx') ? [join(dir, e.name)] : [],
  );
const read = (f) => readFileSync(join(src, f), 'utf8');

test('no screen or component writes its own colour: colours come from useColors()', () => {
  const colour = /#[0-9a-fA-F]{3,8}\b|\brgba?\(|\bhsla?\(/;
  const offenders = tsx('.').filter((f) => !f.endsWith('.stories.tsx') && colour.test(read(f)));
  assert.deepEqual(offenders, []);
});

// Screens moved onto the tokens. Add a screen here when you move it; the list only grows.
const ON_TOKENS = ['app/login.tsx', 'app/home.tsx', 'app/settings.tsx', 'components/LanguageSwitch.tsx'];

test('screens on the tokens use no bare sizes: spacing.*, textStyle(), radius.* instead', () => {
  const bare = /\b(fontSize|lineHeight|fontWeight|gap|rowGap|columnGap|borderRadius|(?:padding|margin)(?:Top|Bottom|Left|Right|Horizontal|Vertical)?)\s*:\s*['"]?-?\d/g;
  const found = ON_TOKENS.flatMap((f) => [...read(f).matchAll(bare)].map((m) => `${f}: ${m[0]}`));
  assert.deepEqual(found, []);
});

test('the guarded screens exist (a rename must update the list)', () => {
  for (const f of ON_TOKENS) assert.ok(read(f).length > 0, f);
});
