import { test } from 'node:test';
import assert from 'node:assert/strict';
import { existsSync, readdirSync, readFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

// English copies of the design canvases (docs/design/canvas/*.en.dc.html) must stay
// structural twins of their Russian originals and carry no Russian text.
const canvasDir = join(dirname(fileURLToPath(import.meta.url)), '..', '..', '..', 'docs', 'design', 'canvas');
const enFiles = readdirSync(canvasDir).filter((f) => f.endsWith('.en.dc.html')).sort();
const tagCount = (html) => (html.match(/</g) ?? []).length;

test('there is at least one English canvas to check', () => {
  assert.ok(enFiles.length > 0, `no *.en.dc.html in ${canvasDir}`);
});

for (const en of enFiles) {
  const ru = en.replace(/\.en\.dc\.html$/, '.dc.html');
  test(`${en}: Russian original exists, no Cyrillic, same element count`, () => {
    assert.ok(existsSync(join(canvasDir, ru)), `missing original ${ru}`);
    const enHtml = readFileSync(join(canvasDir, en), 'utf8');
    const ruHtml = readFileSync(join(canvasDir, ru), 'utf8');
    const cyrillic = enHtml.match(/[Ѐ-ӿ]+/g);
    assert.equal(cyrillic, null, `Cyrillic left in ${en}: ${cyrillic?.slice(0, 5).join(', ')}`);
    assert.match(enHtml, /<html lang="en">/);
    assert.equal(tagCount(enHtml), tagCount(ruHtml), `tag count differs from ${ru}`);
  });
}
