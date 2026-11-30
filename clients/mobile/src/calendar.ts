// Pure helpers for the economic calendar screen (src/app/calendar.tsx): the unit of an entry's numbers, the
// previous / consensus / actual caption, an entry's status and the colour choices of the central-bank card.
// Colours are returned as theme token names, not values, so the screen picks them from useColors().
// Kept free of imports and non-erasable TS so `node --test` can load this file directly.

/** The fields of a calendar entry these helpers read (a subset of Schemas['CalendarEntry']). */
export type EntryLike = {
  at: number;
  kind: string;
  instrument?: string | null;
  done: boolean;
  consensus?: number | null;
  actual?: number | null;
  previous?: number | null;
};

/**
 * Unit of an entry's numbers: rate decisions are in bps (shown as a percent), storms are a volatility percent
 * as is, and everything else (EPS, dividends, coupons, face value) is SPARK minor units.
 */
export type Unit = 'bps' | 'percent' | 'money';

export function unitOf(kind: string): Unit {
  if (kind === 'RATE_DECISION') return 'bps';
  if (kind === 'STORM') return 'percent';
  return 'money';
}

/** One part of the comparison caption: its translation key and the raw number to format in the entry's unit. */
export type ComparePart = { key: 'calendar.previous' | 'calendar.consensus' | 'calendar.actual'; v: number };

/** Previous, consensus, actual — in that order, only those that are known. Empty → the caption is not shown. */
export function compareParts(e: Pick<EntryLike, 'previous' | 'consensus' | 'actual'>): ComparePart[] {
  const parts: ComparePart[] = [];
  if (e.previous != null) parts.push({ key: 'calendar.previous', v: e.previous });
  if (e.consensus != null) parts.push({ key: 'calendar.consensus', v: e.consensus });
  if (e.actual != null) parts.push({ key: 'calendar.actual', v: e.actual });
  return parts;
}

/** React key of an entry: two entries may share time and kind, so the index keeps it unique. */
export function entryKey(e: Pick<EntryLike, 'at' | 'kind' | 'instrument'>, i: number): string {
  return `${e.at}-${e.kind}-${e.instrument ?? ''}-${i}`;
}

/** Status line of an entry: what happened is muted, what is scheduled is highlighted. */
export function entryStatus(done: boolean): { key: 'calendar.done' | 'calendar.scheduled'; tone: 'textSecondary' | 'info' } {
  return done ? { key: 'calendar.done', tone: 'textSecondary' } : { key: 'calendar.scheduled', tone: 'info' };
}

/** Past entries are drawn a little faded. */
export function entryOpacity(done: boolean): number {
  return done ? 0.75 : 1;
}

/** Real rate (policy minus inflation): zero or above is positive, below zero negative. */
export function realRateTone(realRateBps: number): 'positive' | 'negative' {
  return realRateBps >= 0 ? 'positive' : 'negative';
}

/** A storm regime is shown in the warning colour of a loss; calm is plain text. */
export function regimeTone(regime: string): 'negative' | 'textPrimary' {
  return regime === 'STORM' ? 'negative' : 'textPrimary';
}
