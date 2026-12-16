// Pure state transitions and storage names of the local Zustand stores (ADR-0010). No runtime imports, so
// `node --test` can load this file directly; the stores in plan.ts and session.ts only wire these into `set`.

// Persisted storage keys. Renaming one silently drops what is saved under the old name:
// SESSION_STORE logs every user out, PLAN_STORE loses every rebalancing plan.
export const SESSION_STORE = 'vetrilo-session';
export const PLAN_STORE = 'vetrilo-plan';

export type Lang = 'ru' | 'en';

// A new target share for one asset; the other targets are kept and the input is never mutated.
export function withTarget(
  state: { targetsBps: Record<string, number> },
  asset: string,
  bps: number,
): { targetsBps: Record<string, number> } {
  return { targetsBps: { ...state.targetsBps, [asset]: bps } };
}

// When the plan was last checked (simulation ms).
export function checkedAt(now: number): { lastCheck: number } {
  return { lastCheck: now };
}

export function withToken(token: string | null): { token: string | null } {
  return { token };
}

export function withLang(lang: Lang): { lang: Lang } {
  return { lang };
}
