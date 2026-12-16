// The stop ticket's request body, as a pure function: which conditional kind the ticket's choices mean, and the
// PlaceConditionalRequest built from its text fields. Parsing an amount is parseToMinor in src/money.ts; the
// caller passes it in, so this file has no runtime imports and `node --test` loads it directly.
import type { Schemas } from './api/client';

export type Kind = Schemas['ConditionalKind'];
export type Mode = 'SL' | 'TP' | 'TPSL';
export type Side = 'BUY' | 'SELL';
export type SlKind = 'STOP_LIMIT' | 'STOP_MARKET';

/** The ticket's text fields, as typed. */
export type StopTexts = { qty: string; trigger: string; limit: string; activation: string; offset: string; protective: string };
export type StopScales = { priceScale: number; qtyScale: number };
/** parseToMinor from src/money.ts: a positive amount in minor units, or null. */
export type Parse = (text: string, scale: number) => number | null;

/** Stop-loss → the chosen stop kind; take-profit → TRAILING_TP; both → TP_SL (OCO). */
export function kindFor(mode: Mode, slKind: SlKind): Kind {
  return mode === 'SL' ? slKind : mode === 'TP' ? 'TRAILING_TP' : 'TP_SL';
}

/**
 * The request for the ticket, or null when a required field is missing or does not parse. An empty offset or
 * protective spread means 0; an empty (or unparsable) TP_SL limit means 0, a market stop leg.
 */
export function conditionalBody(kind: Kind, side: Side, texts: StopTexts, scales: StopScales, instrument: string, parse: Parse): Schemas['PlaceConditionalRequest'] | null {
  const q = parse(texts.qty, scales.qtyScale);
  if (q === null) return null;
  const price = (s: string) => parse(s, scales.priceScale);
  const orZero = (s: string) => (s.trim() === '' ? 0 : price(s));
  const base = { instrument, kind, side, qty: q };
  const trigger = price(texts.trigger);
  if (kind === 'STOP_MARKET') return trigger !== null ? { ...base, triggerPrice: trigger } : null;
  if (kind === 'STOP_LIMIT') {
    const limit = price(texts.limit);
    return trigger !== null && limit !== null ? { ...base, triggerPrice: trigger, limitPrice: limit } : null;
  }
  const activationPrice = price(texts.activation);
  const offset = orZero(texts.offset);
  const protectiveSpread = orZero(texts.protective);
  if (activationPrice === null || offset === null || protectiveSpread === null) return null;
  const tp = { activationPrice, offset, protectiveSpread };
  if (kind === 'TRAILING_TP') return { ...base, ...tp };
  if (trigger === null) return null;
  const limitPrice = texts.limit.trim() === '' ? 0 : (price(texts.limit) ?? 0);
  return { ...base, triggerPrice: trigger, limitPrice, ...tp };
}
