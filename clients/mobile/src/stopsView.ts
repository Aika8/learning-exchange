// Pure helpers for the stops list (src/components/StopsList.tsx): which price levels a conditional order shows, by
// kind, and the tone of its state badge. The component translates the keys, formats the prices with formatMinor and
// maps the tone to a theme colour from useColors(); this file returns neither words nor colours.
// Kept free of runtime imports and non-erasable TS so `node --test` can load this file directly.

import type { components } from './api/schema';

type Schemas = components['schemas'];
export type ConditionalKind = Schemas['ConditionalKind'];
export type ConditionalState = Schemas['ConditionalState'];

/** The part of a conditional order read here (a subset of Schemas['ConditionalOrder']). */
export type LevelsOrder = { kind: ConditionalKind; triggerPrice: number; limitPrice: number; activationPrice: number; offset: number };

/** One level of a rule: an i18n key (`stops.<key>`), its price in minor units and, for a trailing level, the offset. */
export type LevelPart = { key: 'triggerShort' | 'limitShort' | 'tpShort'; price: number; offset?: number };

export type StateTone = 'positive' | 'negative' | 'accent' | 'muted';

/** States in which the rule has fired: it sent (or tried to send) its order. */
export const FIRED: ReadonlySet<string> = new Set(['TRIGGERED', 'SUBMITTED', 'PARTIALLY_FILLED', 'FILLED', 'UNFILLED', 'REJECTED']);

/** Price levels a conditional order shows: trigger (all but trailing TP), limit (stop-limit, or TP/SL with a limit price), trailing TP. */
export function levelParts(o: LevelsOrder): LevelPart[] {
  const parts: LevelPart[] = [];
  if (o.kind !== 'TRAILING_TP') parts.push({ key: 'triggerShort', price: o.triggerPrice });
  if (o.kind === 'STOP_LIMIT' || (o.kind === 'TP_SL' && o.limitPrice > 0)) parts.push({ key: 'limitShort', price: o.limitPrice });
  if (o.kind === 'TRAILING_TP' || o.kind === 'TP_SL') parts.push({ key: 'tpShort', price: o.activationPrice, offset: o.offset });
  return parts;
}

/** Tone of the state badge: filled → positive, rejected or unfilled → negative, other fired states → accent, the rest muted. */
export function stateTone(state: ConditionalState): StateTone {
  if (state === 'FILLED') return 'positive';
  if (state === 'REJECTED' || state === 'UNFILLED') return 'negative';
  return FIRED.has(state) ? 'accent' : 'muted';
}
