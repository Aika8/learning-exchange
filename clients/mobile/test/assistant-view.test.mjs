import { test } from 'node:test';
import assert from 'node:assert/strict';
import { QUESTION_MAX, QUICK_QUESTIONS, askLang, cleanQuestion, sourceLabel } from '../src/assistantView.ts';

test('answer language: en* → en, anything else → ru', () => {
  assert.equal(askLang('en-US'), 'en');
  assert.equal(askLang('en'), 'en');
  assert.equal(askLang('ru'), 'ru');
  assert.equal(askLang('kk'), 'ru');
  assert.equal(askLang(undefined), 'ru');
});

test('question: trimmed, null when blank', () => {
  assert.equal(cleanQuestion(''), null);
  assert.equal(cleanQuestion('   \n\t '), null);
  assert.equal(cleanQuestion(undefined), null);
  assert.equal(cleanQuestion('  what did I pay?  '), 'what did I pay?');
});

test('question: cut to the input limit of 500 characters', () => {
  assert.equal(QUESTION_MAX, 500);
  const q = cleanQuestion('a'.repeat(600));
  assert.equal(q.length, 500);
  assert.equal(q, 'a'.repeat(500));
  assert.equal(cleanQuestion('  ' + 'b'.repeat(500) + '  '), 'b'.repeat(500));
});

test('quick questions: three keys in screen order', () => {
  assert.deepEqual([...QUICK_QUESTIONS], ['assistant.q.expectations', 'assistant.q.costs', 'assistant.q.session']);
});

test('source label: model with its name, template otherwise, guarded passed through', () => {
  assert.deepEqual(sourceLabel({ source: 'CLAUDE', model: 'm-1', guarded: false }),
    { key: 'assistant.sourceModel', params: { model: 'm-1' }, guarded: false });
  assert.deepEqual(sourceLabel({ source: 'CLAUDE', model: 'm-1', guarded: true }),
    { key: 'assistant.sourceModel', params: { model: 'm-1' }, guarded: true });
  assert.deepEqual(sourceLabel({ source: 'TEMPLATE', model: null, guarded: false }),
    { key: 'assistant.sourceTemplate', params: {}, guarded: false });
  assert.deepEqual(sourceLabel({ source: 'TEMPLATE', guarded: true }),
    { key: 'assistant.sourceTemplate', params: {}, guarded: true });
});

test('source label: a model answer without a model name gets an empty name', () => {
  assert.deepEqual(sourceLabel({ source: 'CLAUDE', guarded: false }).params, { model: '' });
  assert.deepEqual(sourceLabel({ source: 'CLAUDE', model: null, guarded: true }).params, { model: '' });
});
