// «Реальный мир»: the server sends stable codes (api: RealSource.id, RealBaseRate.bankId, PaperPosition.source) and an
// English name; the client shows its own label in the user's language and falls back to that name for a code it does
// not know. Same file in clients/web and clients/mobile (a test keeps them equal).
type Translate = (key: string, options: { defaultValue: string }) => string;

/** Label of a data source, e.g. `static-sample`. */
export function sourceLabel(t: Translate, id: string, fallback?: string): string {
  return t(`real.sources.${id}`, { defaultValue: fallback ?? id });
}

/** Label of a central bank, e.g. `NBK`. */
export function bankLabel(t: Translate, id: string, fallback: string): string {
  return t(`real.banks.${id}`, { defaultValue: fallback });
}
