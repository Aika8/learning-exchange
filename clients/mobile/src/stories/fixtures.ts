import type { components } from '../api/schema';

// Fixed server answers for screen stories: the same numbers every run, so screenshots compare.
export const me: components['schemas']['AccountDetails'] = {
  accountId: 'acc-7f3a',
  name: 'Аня',
  balances: [
    { asset: 'SPARK', available: 1_254_075, reserved: 30_000 },
    { asset: 'SILK', available: 40, reserved: 5 },
    { asset: 'AMBER', available: 12, reserved: 0 },
  ],
};
