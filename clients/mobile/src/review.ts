// Pure helpers for the session review screen (src/app/review.tsx): the colour token of a result or an R value, the
// dash for a missing R, and the i18n key of a group's label. Win rate, average R and expectancy are computed by the
// server (SessionReview in api/openapi.yaml) and only displayed here; R formatting itself is `formatR` in
// src/finance.ts — this file does not repeat it.
// Kept free of imports and non-erasable TS so `node --test` can load this file directly.

/** Colour token of a value; the screen maps it to c.textPrimary / c.positive / c.negative. */
export type SignTone = 'textPrimary' | 'positive' | 'negative';

/**
 * Missing or zero is neutral, above zero is green, below zero is red. The sign is taken after `Math.trunc`, as
 * `formatR` does, so a fraction it prints as "0 R" stays neutral instead of green or red.
 */
export function signTone(x: number | null | undefined): SignTone {
  if (x == null) return 'textPrimary';
  const whole = Math.trunc(x);
  if (whole === 0) return 'textPrimary';
  return whole > 0 ? 'positive' : 'negative';
}

/** The R text: a dash when the server has no R (no order with a planned risk), else `format(x)`. */
export function rText(x: number | null | undefined, format: (rX100: number) => string): string {
  return x == null ? '—' : format(x);
}

/** Which way the orders are grouped; also the i18n namespace of the group keys. */
export type GroupBy = 'mood' | 'marketState';

/** The i18n key of a group's label: NONE (the note left it empty) has its own, the rest are `<prefix>.<key>`. */
export function groupLabelKey(key: string, prefix: GroupBy): string {
  return key === 'NONE' ? 'review.none' : `${prefix}.${key}`;
}

/** The testID of a group row. */
export function groupTestId(key: string, prefix: GroupBy): string {
  return `review-${prefix}-${key}`;
}
