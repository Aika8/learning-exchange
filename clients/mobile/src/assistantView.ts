// Pure helpers for the assistant screen (src/app/assistant.tsx): the answer language sent with a question,
// the cleaned question, the quick-question keys and the i18n label of where the answer came from.
// Kept free of runtime imports and non-erasable TS so `node --test` can load this file directly.

/** Longest question the screen sends; the same limit as the input's `maxLength`. */
export const QUESTION_MAX = 500;

/** i18n keys of the quick questions, in the order the screen shows them. */
export const QUICK_QUESTIONS = ['assistant.q.expectations', 'assistant.q.costs', 'assistant.q.session'] as const;

/** Language of the answer: `en` for any English UI language (`en`, `en-US`…), `ru` for everything else. */
export function askLang(i18nLanguage: string | null | undefined): 'en' | 'ru' {
  return (i18nLanguage ?? '').startsWith('en') ? 'en' : 'ru';
}

/** The question as sent: trimmed and cut to QUESTION_MAX characters; null when nothing is left. */
export function cleanQuestion(text: string | null | undefined): string | null {
  const q = (text ?? '').trim().slice(0, QUESTION_MAX);
  return q === '' ? null : q;
}

export type SourceLabel = {
  key: 'assistant.sourceModel' | 'assistant.sourceTemplate';
  params: { model?: string };
  guarded: boolean;
};

/** Where the answer came from: the model (with its name, empty when unknown) or the template. */
export function sourceLabel(answer: { source: string; model?: string | null; guarded: boolean }): SourceLabel {
  return answer.source === 'CLAUDE'
    ? { key: 'assistant.sourceModel', params: { model: answer.model ?? '' }, guarded: answer.guarded }
    : { key: 'assistant.sourceTemplate', params: {}, guarded: answer.guarded };
}
