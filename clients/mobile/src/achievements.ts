// Pure helpers for the achievements screen (src/app/achievements.tsx): the star, its colour, the row's opacity and
// what the right-hand caption shows (the unlock date, or progress «done/target»). Which achievements exist, their
// order and progress come from the server (the same projection the game reads); the list is shown as it comes.
// Kept free of imports and non-erasable TS so `node --test` can load this file directly.

/** The fields of an achievement these helpers read (a subset of Schemas['Achievement']). */
export type AchievementLike = { unlocked: boolean; at?: number | null; progress: number; target: number };

/** Colour token of the star; the screen maps it to c.positive / c.textSecondary. */
export type StarTone = 'positive' | 'textSecondary';

/** A filled star in green for an unlocked one, an empty grey one otherwise. */
export function star(a: AchievementLike): { glyph: string; tone: StarTone } {
  return a.unlocked ? { glyph: '★', tone: 'positive' } : { glyph: '☆', tone: 'textSecondary' };
}

/** A locked achievement is dimmed. */
export function rowOpacity(a: AchievementLike): number {
  return a.unlocked ? 1 : 0.55;
}

/** The right-hand caption: the unlock time when it is known, else «progress/target» as the server counts it. */
export type Status = { kind: 'date'; at: number } | { kind: 'progress'; text: string };

export function status(a: AchievementLike): Status {
  if (a.unlocked && a.at != null) return { kind: 'date', at: a.at };
  return { kind: 'progress', text: `${a.progress}/${a.target}` };
}
