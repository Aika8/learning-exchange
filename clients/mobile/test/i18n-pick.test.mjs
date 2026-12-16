import { test } from 'node:test';
import assert from 'node:assert/strict';
import { deviceGuess, effectiveLang, switchValue } from '../src/i18n/pick.ts';

test('device guess: en → en, anything else → ru', () => {
  assert.equal(deviceGuess('en'), 'en');
  assert.equal(deviceGuess('ru'), 'ru');
  assert.equal(deviceGuess('kk'), 'ru');
  assert.equal(deviceGuess(undefined), 'ru');
});

test('effective language: the stored choice wins over the device guess', () => {
  assert.equal(effectiveLang('ru', 'en'), 'ru');
  assert.equal(effectiveLang('en', 'ru'), 'en');
});

test('effective language: no stored choice → the device guess', () => {
  assert.equal(effectiveLang(null, 'en'), 'en');
  assert.equal(effectiveLang(null, 'ru'), 'ru');
  assert.equal(effectiveLang(null, deviceGuess('kk')), 'ru');
});

test('switch value: exact en shows en, ru shows ru', () => {
  assert.equal(switchValue('en'), 'en');
  assert.equal(switchValue('ru'), 'ru');
});

test('switch value: en-GB shows ru (current behaviour, kept; changing it is a question for Aika)', () => {
  assert.equal(switchValue('en-GB'), 'ru');
});
