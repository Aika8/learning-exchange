// Pure helpers for the web stop form: which fields may stay empty, parsing, validity and the request body.
// No React and no runtime import of `./api/client` (it reads sessionStorage at import, vitest runs without a DOM).
import type { ConditionalKind } from './api/client';
import { fieldsFor, type ConditionalField } from './m2a';
import { parseToMinor } from './money';

/** Typed text of the price fields, by field; a field never typed is missing. */
export type FieldTexts = Partial<Record<ConditionalField, string>>;
/** Parsed fields of a kind: minor units, `undefined` when left empty, `null` when typed but not a number at this scale. */
export type ParsedFields = Partial<Record<ConditionalField, number | null>>;

/**
 * A field that may stay empty: the protective spread always (the backend's default), and the TP_SL stop leg's limit
 * price (empty = market).
 */
export function isOptional(kind: ConditionalKind, field: ConditionalField): boolean {
  return field === 'protectiveSpread' || (kind === 'TP_SL' && field === 'limitPrice');
}

/** Every field of the kind, parsed at the instrument's price scale. */
export function parseFields(kind: ConditionalKind, texts: FieldTexts, priceScale: number): ParsedFields {
  return Object.fromEntries(
    fieldsFor(kind).map((f) => [f, texts[f]?.trim() ? parseToMinor(texts[f], priceScale) : undefined]),
  ) as ParsedFields;
}

/** The order can be sent: a quantity, no unparsable field, and every required field present. */
export function isValid(kind: ConditionalKind, parsed: ParsedFields, qtyUnits: number | null): boolean {
  return (
    qtyUnits !== null &&
    fieldsFor(kind).every((f) => parsed[f] !== null && (parsed[f] !== undefined || isOptional(kind, f)))
  );
}

/** Body of POST /conditional-orders; the empty fields are left out. Call it only for a valid form. */
export function conditionalBody(input: {
  instrument: string;
  kind: ConditionalKind;
  side: 'BUY' | 'SELL';
  qtyUnits: number;
  parsed: ParsedFields;
}) {
  const prices = Object.fromEntries(Object.entries(input.parsed).filter(([, v]) => v != null)) as Partial<
    Record<ConditionalField, number>
  >;
  return { instrument: input.instrument, kind: input.kind, side: input.side, qty: input.qtyUnits, ...prices };
}
