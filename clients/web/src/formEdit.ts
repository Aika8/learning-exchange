// Pure helpers for forms: a user edit clears the message left under the form by the last submit,
// and a submit result that lands after a later edit is dropped instead of shown under the edited order.

/** Wraps a setter so that every user edit sets the value and then clears the stale form message once. */
export function edited<T>(set: (v: T) => void, clear: () => void): (v: T) => void {
  return (v) => {
    set(v);
    clear();
  };
}

/** Counts user edits; a submit captures `token()` when it starts and shows its result only if `current(token)`. */
export interface EditGuard {
  /** Records one user edit of the order. */
  edit(): void;
  /** The edit count at this moment; capture it when a submit starts. */
  token(): number;
  /** True when no edit happened since `token` was captured. */
  current(token: number): boolean;
}

export function editGuard(): EditGuard {
  let edits = 0;
  return {
    edit: () => {
      edits += 1;
    },
    token: () => edits,
    current: (token) => token === edits,
  };
}
