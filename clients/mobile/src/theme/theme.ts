import { useColorScheme } from 'react-native';
import tokens from './tokens.json';

// Typed theme from docs/design/tokens.json (copy checked by test/tokens.test.mjs).
export type Colors = typeof tokens.color.light;
export const radius = tokens.radius;
export const space = tokens.spacing;
export const type = tokens.typography.scale;
export const touchMin = tokens.touchTargetMin;

/** Named steps of the spacing scale (tokens.spacing, 4-pt grid). Screens use these, never bare numbers. */
export const spacing = {
  xxs: tokens.spacing[1]!,
  xs: tokens.spacing[2]!,
  sm: tokens.spacing[3]!,
  md: tokens.spacing[4]!,
  lg: tokens.spacing[5]!,
  xl: tokens.spacing[6]!,
  xxl: tokens.spacing[7]!,
  xxxl: tokens.spacing[8]!,
} as const;

export type TextVariant = keyof typeof tokens.typography.scale;
type Weight = '400' | '500' | '600' | '700';

/** Size, line height and weight of one step of the type scale, ready for a Text style. */
export function textStyle(variant: TextVariant) {
  const v = tokens.typography.scale[variant];
  return { fontSize: v.size, lineHeight: v.lineHeight, fontWeight: String(v.weight) as Weight };
}

export function useColors(): Colors {
  return useColorScheme() === 'dark' ? tokens.color.dark : tokens.color.light;
}

/** Depth-bar tints from the design canvas (S03): bid/ask backgrounds. */
export function useDepthTints() {
  return useColorScheme() === 'dark'
    ? { bidBg: '#1C2F4A', askBg: '#3A2A1C' }
    : { bidBg: '#E1E9F7', askBg: '#F6E7DA' };
}

/** Dimmed backdrop behind a bottom sheet (order and stop tickets); the same in light and dark. */
export const scrim = 'rgba(5,9,12,0.45)';
