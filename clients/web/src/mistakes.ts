import type { components } from './api/schema';

export type ReviewMistake = components['schemas']['ReviewMistake'];

/** The codes the backend sends (`ReviewMistake.code`, field guide table B); each has a `mistakes.<code>` text. */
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
] as const satisfies readonly ReviewMistake['code'][];

/** `detail` is machine data ("qty=30 median=10"), not display text: key=value pairs separated by spaces. */
export function parseDetail(detail: string): Record<string, string> {
  const out: Record<string, string> = {};
  for (const pair of detail.trim().split(/\s+/)) {
    const eq = pair.indexOf('=');
    if (eq <= 0) continue;
    out[pair.slice(0, eq)] = pair.slice(eq + 1);
  }
  return out;
}

export interface MistakeRow {
  code: string;
  count: number;
  /** Distinct instruments, sorted. */
  instruments: string[];
  /** Simulation time (ms) of the latest one. */
  latest: number;
}

/** One row per code, in the order each code first appears in the list (the backend sends time order). */
export function groupMistakes(list: readonly { code: string; instrument: string; at: number }[]): MistakeRow[] {
  const rows = new Map<string, { count: number; instruments: Set<string>; latest: number }>();
  for (const m of list) {
    const row = rows.get(m.code) ?? { count: 0, instruments: new Set<string>(), latest: m.at };
    row.count += 1;
    row.instruments.add(m.instrument);
    row.latest = Math.max(row.latest, m.at);
    rows.set(m.code, row);
  }
  return [...rows].map(([code, r]) => ({ code, count: r.count, instruments: [...r.instruments].sort(), latest: r.latest }));
}

/** The i18n key of a code's review line; a code this client does not know yet reads `mistakes.OTHER`. */
export function mistakeKey(code: string): string {
  return (MISTAKE_CODES as readonly string[]).includes(code) ? `mistakes.${code}` : 'mistakes.OTHER';
}
