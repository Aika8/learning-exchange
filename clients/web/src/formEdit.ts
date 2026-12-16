// Pure helper for forms: a user edit also clears the message left under the form by the last submit.

/** Wraps a setter so that every user edit sets the value and then clears the stale form message once. */
export function edited<T>(set: (v: T) => void, clear: () => void): (v: T) => void {
  return (v) => {
    set(v);
    clear();
  };
}
