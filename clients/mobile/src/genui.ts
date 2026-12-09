// Pure rules for generated screens (ADR-0042, src/app/ask.tsx): which blocks the app can draw, where a button may go,
// and how a chart's closes become column heights. The server fills every number; nothing is computed here but layout.
// Kept free of imports and non-erasable TS so `node --test` can load this file directly.

export type GenAmount = { value: number; asset: string };
export type GenRow = { label: string; amount?: GenAmount | null; qty?: number | null; at?: number | null; side?: string | null };
export type GenPoint = { at: number; value: number };
export type GenBlock = {
  type: string;
  title?: string | null;
  source?: string | null;
  amount?: GenAmount | null;
  rows?: GenRow[] | null;
  points?: GenPoint[] | null;
  asset?: string | null;
  target?: string | null;
  instrument?: string | null;
  text?: string | null;
};

export type Drawable =
  | { kind: 'summary'; title: string | null; amount: GenAmount }
  | { kind: 'list'; title: string | null; source: string | null; rows: GenRow[] }
  | { kind: 'chart'; title: string | null; asset: string; points: GenPoint[] }
  | { kind: 'button'; title: string; route: Route }
  | { kind: 'text'; text: string };

export type Route = { pathname: string; params?: { id: string } };

/** Screens a generated button may open — the app's own routes, nothing that places an order by itself. */
const ROUTES: Record<string, { pathname: string; withId: boolean }> = {
  home: { pathname: '/home', withId: false },
  statement: { pathname: '/statement', withId: false },
  bonds: { pathname: '/bonds', withId: true },
  instrument: { pathname: '/instrument', withId: true },
  company: { pathname: '/company', withId: true },
  deposits: { pathname: '/deposits', withId: false },
  calendar: { pathname: '/calendar', withId: false },
  funds: { pathname: '/funds', withId: false },
  review: { pathname: '/review', withId: false },
  assistant: { pathname: '/assistant', withId: false },
};

/** The route of a button target, or null for a target the app does not have (the button is then not drawn). */
export function routeOf(target: string | null | undefined, instrument?: string | null): Route | null {
  const r = target ? ROUTES[target] : undefined;
  if (!r) return null;
  return r.withId && instrument ? { pathname: r.pathname, params: { id: instrument } } : { pathname: r.pathname };
}

/**
 * The blocks the app can draw, in order. An unknown type, or a known type without its data, is skipped rather than
 * failing the screen: the server may learn new blocks before the app does.
 */
export function drawable(blocks: readonly GenBlock[] | null | undefined): Drawable[] {
  const out: Drawable[] = [];
  for (const b of blocks ?? []) {
    const title = b.title ?? null;
    if (b.type === 'summary' && b.amount) out.push({ kind: 'summary', title, amount: b.amount });
    else if (b.type === 'list' && Array.isArray(b.rows)) out.push({ kind: 'list', title, source: b.source ?? null, rows: b.rows });
    else if (b.type === 'chart' && Array.isArray(b.points)) out.push({ kind: 'chart', title, asset: b.asset ?? 'SPARK', points: b.points });
    else if (b.type === 'button' && title) {
      const route = routeOf(b.target, b.instrument);
      if (route) out.push({ kind: 'button', title, route });
    } else if (b.type === 'text' && b.text) out.push({ kind: 'text', text: b.text });
  }
  return out;
}

/**
 * Heights (px) of a chart's closes as dots between the lowest and highest close (both labelled on the chart), so a
 * small move is not drawn as a tall bar from zero; a flat series sits at half height.
 */
export function columns(points: readonly GenPoint[], height: number, minPx = 4): number[] {
  if (points.length === 0) return [];
  const values = points.map((p) => p.value);
  const min = Math.min(...values);
  const max = Math.max(...values);
  if (max === min) return values.map(() => Math.round(height / 2));
  return values.map((v) => Math.round(minPx + ((v - min) * (height - minPx)) / (max - min)));
}

/**
 * What a row's amount means, by the block's source: a per-unit price (holdings: last price; trades: the fill price)
 * is shown as «price …» next to the quantity, never as if it were the row's total; anything else is the row's total.
 */
export function amountRole(source: string | null | undefined): 'price' | 'total' {
  return source === 'portfolio.positions' || source === 'trades.recent' ? 'price' : 'total';
}

/** i18n key for who built the screen (`ask.origin.*`). */
export function originKey(origin: string): string {
  return origin === 'CLAUDE' || origin === 'RULES' ? `ask.origin.${origin}` : 'ask.origin.TEXT';
}

/** i18n key for why the first step did not answer, or null when it did. */
export function fallbackKey(reason: string | null | undefined): string | null {
  const known = ['NO_PLAN', 'INVALID_PLAN', 'MODEL_ERROR', 'ADVICE_QUESTION', 'ADVICE_TEXT'];
  return reason && known.includes(reason) ? `ask.fallback.${reason}` : null;
}

/** The request language from the app's language ('en-GB' → 'en'; anything else → 'ru'). */
export function langOf(language: string): 'ru' | 'en' {
  return language.startsWith('en') ? 'en' : 'ru';
}
