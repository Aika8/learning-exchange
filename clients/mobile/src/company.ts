// Pure helpers for the company card screen (src/app/company.tsx): the sign and colour of the report surprise,
// past reports newest first, the marks on the price chart, and the status / side choices of dividend and
// insider rows. Colours are returned as theme token names, not values, so the screen picks them from useColors().
// Kept free of imports and non-erasable TS so `node --test` can load this file directly.

/** An amount in minor units, or a dash when the server has none. `fmt` is the screen's formatter. */
export function orDash(v: number | null | undefined, fmt: (v: number) => string): string {
  return v == null ? '—' : fmt(v);
}

/** Company name in the app's language: Russian for any `ru*` locale, English otherwise. */
export function localName(name: { ru: string; en: string }, lang: string): string {
  return lang.startsWith('ru') ? name.ru : name.en;
}

/** Surprise of the last report against consensus (bps): meeting it exactly counts as positive. */
export function surpriseTone(surpriseBps: number): 'positive' | 'negative' {
  return surpriseBps >= 0 ? 'positive' : 'negative';
}

/** A past report beat or met consensus EPS → positive; missed it → negative. */
export function reportTone(r: { eps: number; consensusEps: number }): 'positive' | 'negative' {
  return r.eps >= r.consensusEps ? 'positive' : 'negative';
}

/** Past reports newest first; the input is left untouched. */
export function pastReports<T extends { ts: number }>(reports: readonly T[] | undefined | null): T[] {
  return (reports ?? []).slice().sort((a, b) => b.ts - a.ts);
}

/** A mark on the price chart: ex-date, record date or pay date of a dividend. */
export type DividendMark = { at: number; perShare: number; kind: 'ex' | 'record' | 'pay' };

/** Every dividend gives its ex-date, plus its record and pay dates when they are known, in that order. */
export function dividendMarks(
  dividends: readonly { exDate: number; recordDate?: number | null; payDate?: number | null; perShare: number }[],
): DividendMark[] {
  return dividends.flatMap((d) => {
    const marks: DividendMark[] = [{ at: d.exDate, perShare: d.perShare, kind: 'ex' }];
    if (d.recordDate != null) marks.push({ at: d.recordDate, perShare: d.perShare, kind: 'record' });
    if (d.payDate != null) marks.push({ at: d.payDate, perShare: d.perShare, kind: 'pay' });
    return marks;
  });
}

/** Dividend status: paid is positive, planned is a warning. */
export function dividendStatus(paid: boolean): { key: 'company.paid' | 'company.planned'; tone: 'positive' | 'warning' } {
  return paid ? { key: 'company.paid', tone: 'positive' } : { key: 'company.planned', tone: 'warning' };
}

/** Insider trade side: a buy uses the bid colour, a sell the ask colour. */
export function insiderSide(side: string): { key: 'company.insiderBuy' | 'company.insiderSell'; tone: 'bid' | 'ask' } {
  return side === 'BUY' ? { key: 'company.insiderBuy', tone: 'bid' } : { key: 'company.insiderSell', tone: 'ask' };
}
