import { describe, expect, it } from 'vitest';
import { edited } from './formEdit';

describe('edited', () => {
  it('sets the value and then clears the message once', () => {
    const calls: string[] = [];
    const onEdit = edited<string>((v) => calls.push(`set:${v}`), () => calls.push('clear'));
    onEdit('3');
    expect(calls).toEqual(['set:3', 'clear']);
  });

  it('clears on every edit, not only the first', () => {
    let cleared = 0;
    const values: number[] = [];
    const onEdit = edited<number>((v) => values.push(v), () => { cleared += 1; });
    onEdit(1);
    onEdit(2);
    expect(values).toEqual([1, 2]);
    expect(cleared).toBe(2);
  });
});
