import type { MarketSocket } from './socket';

/** Anything the effect can hold: it only needs to be closed. */
export type Closable = Pick<MarketSocket, 'close'>;

/**
 * The body of the effect that owns the live socket. With a token it makes a socket, hands it to `hold`, and returns a
 * cleanup that closes it and holds `null`; with no token (null or empty, as the old `token ? … : null`) it holds `null` and cleans up nothing. Because each setup makes
 * its own socket, React StrictMode's setup → cleanup → setup in dev ends holding an open one (a socket in `useMemo`
 * would be closed by the cleanup and kept). `socket.ts` is imported for its type only: it reads config at import.
 */
export function socketEffect<S extends Closable>(
  token: string | null,
  make: (token: string) => S,
  hold: (s: S | null) => void,
): () => void {
  if (!token) {
    hold(null);
    return () => {};
  }
  const s = make(token);
  hold(s);
  return () => {
    s.close();
    hold(null);
  };
}
