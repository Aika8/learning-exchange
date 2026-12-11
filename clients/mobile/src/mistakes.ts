// Review lines for the trading mistakes the server finds (SessionReview.mistakes in api/openapi.yaml, field guide
// table B in docs/teaching/field-guide-lessons.md). The server sends a code and `detail` — the numbers as key=value
// pairs, not display text; this module turns them into interpolation values and picks the i18n key. It names what
// happened; it never advises.
// Kept free of imports and non-erasable TS so `node --test` can load this file directly: the money and percent
// formatters come in as parameters (the screen passes f.money and bpsToPercent).

/** Every code TradingMistakes.Code has today; a later batch adds codes, and an unknown one gets `mistakes.OTHER`. */
export const MISTAKE_CODES = [
  'B1_CHASING_A_MOVE',
  'B2_BEFORE_REPORT',
  'B3_NO_REASON',
  'B4_WIDE_SPREAD',
  'B6_AVERAGING_DOWN',
  'B7_NO_EXIT_PLAN',
  'B8_SIZE_AFTER_LOSS',
  'B8_SIZE_AFTER_STREAK',
  'B9_IN_STORM',
  'B10_REVENGE',
] as const;

export type MistakeCode = (typeof MISTAKE_CODES)[number];

/** The part of ReviewMistake this module reads; `code` is a plain string so a code added later still fits. */
export type MistakeLike = { code: string; detail: string };

export type MistakeFormat = {
  /** Minor units of the review's currency → display text. */
  money: (minor: number) => string;
  /** Basis points → percent number text (without the % sign; the sentence has it). */
  percent: (bps: number) => string;
};

type Values = Record<string, string>;
type Detail = Record<string, number>;

const MINUTE_MS = 60_000;

const money = (d: Detail, f: MistakeFormat, k: string): string => f.money(d[k] as number);
const count = (d: Detail, k: string): string => String(d[k]);
/** `loss` is the realised P&L of the losing close (negative); the sentence names its size. */
const lossSize = (d: Detail, f: MistakeFormat): string => f.money(Math.abs(d.loss as number));

/** Per code: the detail keys it needs and the values for its sentence. */
const BUILD: Record<MistakeCode, { needs: string[]; values: (d: Detail, f: MistakeFormat) => Values }> = {
  B1_CHASING_A_MOVE: { needs: ['riseBps'], values: (d, f) => ({ rise: f.percent(d.riseBps as number) }) },
  B2_BEFORE_REPORT: { needs: ['daysBefore'], values: (d) => ({ days: count(d, 'daysBefore') }) },
  B3_NO_REASON: { needs: [], values: () => ({}) },
  B4_WIDE_SPREAD: {
    needs: ['spread', 'median'],
    values: (d, f) => ({ spread: money(d, f, 'spread'), usual: money(d, f, 'median') }),
  },
  B6_AVERAGING_DOWN: {
    needs: ['price', 'avgCost'],
    values: (d, f) => ({ price: money(d, f, 'price'), avgCost: money(d, f, 'avgCost') }),
  },
  B7_NO_EXIT_PLAN: {
    needs: ['held', 'covered'],
    values: (d) => ({ held: count(d, 'held'), uncovered: String((d.held as number) - (d.covered as number)) }),
  },
  B8_SIZE_AFTER_LOSS: {
    needs: ['qty', 'median', 'loss'],
    values: (d, f) => ({ qty: count(d, 'qty'), usual: count(d, 'median'), loss: lossSize(d, f) }),
  },
  B8_SIZE_AFTER_STREAK: {
    needs: ['qty', 'median', 'streak'],
    values: (d) => ({ qty: count(d, 'qty'), usual: count(d, 'median'), wins: count(d, 'streak') }),
  },
  B9_IN_STORM: { needs: [], values: () => ({}) },
  B10_REVENGE: {
    needs: ['lossAgoMs', 'loss'],
    values: (d, f) => ({
      minutes: String(Math.max(1, Math.ceil((d.lossAgoMs as number) / MINUTE_MS))),
      loss: lossSize(d, f),
    }),
  },
};

/** "qty=3 median=1 loss=-500" → { qty: 3, median: 1, loss: -500 }; a pair that is not key=<integer> is skipped. */
export function parseDetail(detail: string): Detail {
  const out: Detail = {};
  for (const pair of detail.trim().split(/\s+/)) {
    const m = /^([A-Za-z][A-Za-z0-9]*)=(-?\d+)$/.exec(pair);
    if (!m) continue;
    const n = Number(m[2]);
    if (Number.isSafeInteger(n)) out[m[1] as string] = n;
  }
  return out;
}

export function isMistakeCode(code: string): code is MistakeCode {
  return (MISTAKE_CODES as readonly string[]).includes(code);
}

/** The i18n key and values of one mistake: `mistakes.<CODE>`, or `mistakes.OTHER` for an unknown code or a detail
 *  that lacks a number the sentence needs. */
export function mistakeMessage(m: MistakeLike, f: MistakeFormat): { key: string; values: Values } {
  if (!isMistakeCode(m.code)) return { key: 'mistakes.OTHER', values: {} };
  const build = BUILD[m.code];
  const d = parseDetail(m.detail);
  if (!build.needs.every((k) => k in d)) return { key: 'mistakes.OTHER', values: {} };
  return { key: `mistakes.${m.code}`, values: build.values(d, f) };
}

/** The review line of one mistake, through the screen's `t`. */
export function mistakeText(m: MistakeLike, t: (key: string, values: Values) => string, f: MistakeFormat): string {
  const { key, values } = mistakeMessage(m, f);
  return t(key, values);
}

/** The part of ReviewMistake the grouping reads. */
export type MistakeEvent = MistakeLike & { instrument: string; at: number };

/** One review row: a code, how often it happened, where, and the latest occurrence (its `detail` words the row). */
export type MistakeGroup = {
  code: string;
  count: number;
  /** Distinct instruments, sorted. */
  instruments: string[];
  /** Simulation time (ms) of the latest occurrence. */
  latestAt: number;
  /** The latest occurrence itself, for `mistakeText`. */
  latest: MistakeEvent;
};

/** One row per code with its count, instruments and the latest `at`; most frequent first, then the most recent,
 *  then by code so equal rows keep one order. An empty list gives an empty array. */
export function groupMistakes(list: readonly MistakeEvent[]): MistakeGroup[] {
  const byCode = new Map<string, { count: number; instruments: Set<string>; latest: MistakeEvent }>();
  for (const m of list) {
    const g = byCode.get(m.code);
    if (!g) {
      byCode.set(m.code, { count: 1, instruments: new Set([m.instrument]), latest: m });
      continue;
    }
    g.count += 1;
    g.instruments.add(m.instrument);
    if (m.at >= g.latest.at) g.latest = m;
  }
  return [...byCode.entries()]
    .map(([code, g]) => ({
      code,
      count: g.count,
      instruments: [...g.instruments].sort(),
      latestAt: g.latest.at,
      latest: g.latest,
    }))
    .sort((a, b) => b.count - a.count || b.latestAt - a.latestAt || (a.code < b.code ? -1 : a.code > b.code ? 1 : 0));
}
