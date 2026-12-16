import type { components } from './schema';

// Pure: no runtime imports, so the error rules can be tested without sessionStorage or the network.
type Problem = components['schemas']['Problem'];

/** Error carrying the contract's Problem code, so the UI can translate it. */
export class ApiError extends Error {
  readonly code: string;

  constructor(code: string) {
    super(code);
    this.code = code;
  }
}

/** What openapi-fetch returns; `response` is absent only in hand-made results. */
export type FetchResult<T> = { data?: T; error?: unknown; response?: { status: number } };

/**
 * The code of a failed response: the Problem's code when the body has one, else from the status
 * (401 → UNAUTHORIZED, 5xx → SERVER), else BAD_REQUEST.
 */
export function failureCode(error: unknown, status?: number): string {
  // Read loosely: a proxy or a newer server may send a body or a code the contract does not list.
  const code: unknown = (error as Partial<Problem> | null | undefined)?.code;
  if (typeof code === 'string' && code !== '') return code;
  if (status === 401) return 'UNAUTHORIZED';
  if (status !== undefined && status >= 500) return 'SERVER';
  return 'BAD_REQUEST';
}

export function unwrap<T>(r: FetchResult<T>): T {
  if (r.error !== undefined || r.data === undefined) {
    throw new ApiError(failureCode(r.error, r.response?.status));
  }
  return r.data;
}

/** Network failures become NETWORK so the UI can say "server unreachable"; an ApiError passes through. */
export async function call<T>(p: Promise<FetchResult<T>>): Promise<T> {
  try {
    return unwrap(await p);
  } catch (e) {
    throw e instanceof ApiError ? e : new ApiError('NETWORK');
  }
}

/**
 * The i18n key for an error: `errors.<CODE>` for a code in `known`, `errors.BAD_REQUEST` for an
 * unknown code, `errors.NETWORK` for anything that is not an ApiError.
 */
export function errorKey(e: unknown, known: readonly string[]): string {
  if (!(e instanceof ApiError)) return 'errors.NETWORK';
  return known.includes(e.code) ? `errors.${e.code}` : 'errors.BAD_REQUEST';
}
