import { describe, expect, it } from 'vitest';
import { editGuard } from './formEdit';

describe('editGuard', () => {
  it('drops the result of a submit made before the last edit', () => {
    const guard = editGuard();
    const submitted = guard.token();
    guard.edit();
    expect(guard.current(submitted)).toBe(false);
  });

  it('shows the result of the latest submit', () => {
    const guard = editGuard();
    const first = guard.token();
    guard.edit();
    guard.edit();
    const latest = guard.token();
    expect(guard.current(first)).toBe(false);
    expect(guard.current(latest)).toBe(true);
  });

  it('shows the result when nothing was edited since the submit', () => {
    const guard = editGuard();
    expect(guard.current(guard.token())).toBe(true);
  });
});
