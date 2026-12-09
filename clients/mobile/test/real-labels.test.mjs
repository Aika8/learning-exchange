import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import i18next from 'i18next';
import { bankLabel, sourceLabel } from '../src/realLabels.ts';

// «Реальный мир»: the server sends codes (RealSource.id, RealBaseRate.bankId); the apps show their own labels.
const read = (p) => readFileSync(new URL(p, import.meta.url), 'utf8');
const sample = JSON.parse(read('../../../backend/app/src/main/resources/real/sample.json'));

test('realLabels.ts matches the web client', () => {
  assert.equal(read('../src/realLabels.ts'), read('../../web/src/realLabels.ts'));
});

test('every source and bank code the server ships has a label in both apps and both languages', () => {
  for (const app of ['mobile', 'web']) {
    for (const lang of ['ru', 'en']) {
      const real = JSON.parse(read(`../../${app}/src/i18n/${lang}.json`)).real;
      assert.ok(real.sources?.[sample.source.id], `${app}/${lang}: real.sources.${sample.source.id}`);
      assert.ok(real.banks?.[sample.baseRate.bankId], `${app}/${lang}: real.banks.${sample.baseRate.bankId}`);
    }
  }
});

test('labels follow the language; an unknown code falls back to the server name', async () => {
  const i18n = i18next.createInstance();
  const res = (l) => ({ translation: JSON.parse(read(`../src/i18n/${l}.json`)) });
  await i18n.init({ lng: 'ru', resources: { ru: res('ru'), en: res('en') }, interpolation: { escapeValue: false } });
  const t = i18n.t.bind(i18n);
  assert.match(sourceLabel(t, 'static-sample', 'Recorded sample'), /^Записанный образец/);
  assert.match(bankLabel(t, 'NBK', 'National Bank'), /^Национальный банк Казахстана/);
  assert.equal(sourceLabel(t, 'live-feed-x', 'Some Feed'), 'Some Feed');
  assert.equal(sourceLabel(t, 'live-feed-x'), 'live-feed-x');
  await i18n.changeLanguage('en');
  assert.equal(sourceLabel(t, 'static-sample'), 'Recorded sample (illustrative values, not official)');
});
