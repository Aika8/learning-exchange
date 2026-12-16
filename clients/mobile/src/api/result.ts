// Pure: no runtime imports, so `node --test` loads it directly (client.ts pulls in Expo config and cannot be).

/** What openapi-fetch resolves to; `response` is there on real calls and optional in tests. */
export type FetchResult<T> = { data?: T; error?: unknown; response?: { status: number } };

export class ApiError extends Error {
  readonly code: string;
  constructor(code: string) {
    super(code);
    this.code = code;
  }
}

function codeOf(r: FetchResult<unknown>): string {
  // Read loosely: a proxy or a crashed server may answer with any body, not a Problem.
  const code = (r.error as { code?: unknown } | null | undefined)?.code;
  if (typeof code === 'string' && code !== '') return code;
  const status = r.response?.status;
  if (status !== undefined && status >= 500) return 'SERVER';
  if (status === 401) return 'UNAUTHORIZED';
  return 'BAD_REQUEST';
}

/** The data, or an ApiError: the Problem code, else SERVER for a 5xx, UNAUTHORIZED for a 401, else BAD_REQUEST. */
export function unwrap<T>(r: FetchResult<T>): T {
  if (r.error !== undefined || r.data === undefined) throw new ApiError(codeOf(r));
  return r.data;
}

/** Network failures become NETWORK so the UI can say "server unreachable"; an ApiError passes through unchanged. */
export async function call<T>(p: Promise<FetchResult<T>>): Promise<T> {
  try {
    return unwrap(await p);
  } catch (e) {
    throw e instanceof ApiError ? e : new ApiError('NETWORK');
  }
}

/**
 * The i18n key for an error: `errors.<CODE>` when the catalogue knows the code, `errors.BAD_REQUEST` for an unknown
 * code, `errors.NETWORK` for anything that is not an ApiError.
 */
export function errorKey(e: unknown, known: ReadonlySet<string> | readonly string[]): string {
  if (!(e instanceof ApiError)) return 'errors.NETWORK';
  const has = Array.isArray(known) ? known.includes(e.code) : (known as ReadonlySet<string>).has(e.code);
  return has ? `errors.${e.code}` : 'errors.BAD_REQUEST';
}
