import type { ReactNode } from 'react';
import { Pressable, ScrollView, StyleSheet, Text, TextInput, View, type StyleProp, type TextInputProps, type ViewStyle } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { useTranslation } from 'react-i18next';
import { radius, spacing, textStyle, touchMin, useColors } from '../theme/theme';

// The app's building blocks, all drawn from the design tokens (ADR-0044). Their catalogue: ui.stories.tsx (Storybook).

export function Screen({ children, footer }: { children: ReactNode; footer?: ReactNode }) {
  const c = useColors();
  return (
    <SafeAreaView style={{ flex: 1, backgroundColor: c.bg }} edges={['top', 'left', 'right']}>
      <ScrollView contentContainerStyle={{ padding: spacing.md, gap: spacing.sm }}>{children}</ScrollView>
      {footer}
    </SafeAreaView>
  );
}

export function Card({ children, style }: { children: ReactNode; style?: StyleProp<ViewStyle> }) {
  const c = useColors();
  return (
    <View style={[{ backgroundColor: c.surface, borderRadius: radius.md, padding: spacing.md, borderWidth: StyleSheet.hairlineWidth, borderColor: c.border }, style]}>
      {children}
    </View>
  );
}

export function Title({ children }: { children: ReactNode }) {
  const c = useColors();
  return <Text style={{ ...textStyle('title'), color: c.textPrimary }}>{children}</Text>;
}

export function Caption({ children, color, testID }: { children: ReactNode; color?: string; testID?: string }) {
  const c = useColors();
  return <Text testID={testID} style={{ ...textStyle('caption'), color: color ?? c.textSecondary }}>{children}</Text>;
}

export function Body({ children, color, bold, num }: { children: ReactNode; color?: string; bold?: boolean; num?: boolean }) {
  const c = useColors();
  return (
    <Text style={{ ...textStyle('body'), color: color ?? c.textPrimary, fontWeight: bold ? '600' : '400', fontVariant: num ? ['tabular-nums'] : undefined }}>
      {children}
    </Text>
  );
}

/** «учебные деньги» badge from the design system. */
export function PracticeChip() {
  const c = useColors();
  const { t } = useTranslation();
  return (
    <View style={{ backgroundColor: c.surfaceAlt, borderRadius: radius.pill, paddingHorizontal: 10, paddingVertical: 2 }}>
      <Caption color={c.accent}>{t('app.practice')}</Caption>
    </View>
  );
}

export function Button({ title, onPress, color, disabled, testID }: { title: string; onPress: () => void; color?: string; disabled?: boolean; testID?: string }) {
  const c = useColors();
  return (
    <Pressable
      testID={testID}
      accessibilityRole="button"
      onPress={onPress}
      disabled={disabled}
      style={({ pressed }) => ({ backgroundColor: color ?? c.primary, borderRadius: radius.md, minHeight: touchMin + 4, paddingHorizontal: spacing.xs, alignItems: 'center', justifyContent: 'center', opacity: disabled ? 0.5 : pressed ? 0.85 : 1, flex: 1 })}
    >
      <Text style={{ ...textStyle('headline'), color: c.onPrimary, textAlign: 'center' }}>{title}</Text>
    </Pressable>
  );
}

export function Segmented<T extends string>({ value, options, onChange, testIDPrefix }: { value: T; options: { value: T; label: string }[]; onChange: (v: T) => void; testIDPrefix?: string }) {
  const c = useColors();
  return (
    <View style={{ flexDirection: 'row', backgroundColor: c.surfaceAlt, borderRadius: radius.sm, padding: 2 }}>
      {options.map((o) => (
        <Pressable
          key={o.value}
          testID={testIDPrefix ? `${testIDPrefix}-${o.value}` : undefined}
          accessibilityRole="button"
          accessibilityState={{ selected: o.value === value }}
          onPress={() => onChange(o.value)}
          style={{ flex: 1, minHeight: touchMin - 8, alignItems: 'center', justifyContent: 'center', borderRadius: radius.sm - 2, backgroundColor: o.value === value ? c.surface : 'transparent' }}
        >
          <Text style={{ color: o.value === value ? c.textPrimary : c.textSecondary, fontWeight: '600' }}>{o.label}</Text>
        </Pressable>
      ))}
    </View>
  );
}

/** Wrapping single-choice chips; pressing the chosen one clears it (an optional choice). */
export function Chips<T extends string>({ value, options, onChange, testIDPrefix }: { value: T | null; options: { value: T; label: string }[]; onChange: (v: T | null) => void; testIDPrefix?: string }) {
  const c = useColors();
  return (
    <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: 6 }}>
      {options.map((o) => {
        const on = o.value === value;
        return (
          <Pressable
            key={o.value}
            testID={testIDPrefix ? `${testIDPrefix}-${o.value}` : undefined}
            accessibilityRole="button"
            accessibilityState={{ selected: on }}
            onPress={() => onChange(on ? null : o.value)}
            style={{ paddingHorizontal: 12, paddingVertical: 6, borderRadius: radius.pill, backgroundColor: on ? c.primary : c.surfaceAlt }}
          >
            <Text style={{ color: on ? c.onPrimary : c.textPrimary, fontWeight: '600', fontSize: textStyle('caption').fontSize + 1 }}>{o.label}</Text>
          </Pressable>
        );
      })}
    </View>
  );
}

/** Buttons side by side, sharing the width equally. */
export function ButtonRow({ children }: { children: ReactNode }) {
  return <View style={{ flexDirection: 'row', gap: spacing.xs }}>{children}</View>;
}

/** A thin line between rows of a card. */
export function Divider() {
  const c = useColors();
  return <View style={{ height: 1, backgroundColor: c.border }} />;
}

/** The big tabular number of a balance or a price. */
export function BigNumber({ children, color, testID }: { children: ReactNode; color?: string; testID?: string }) {
  const c = useColors();
  return (
    <Text testID={testID} style={{ ...textStyle('numericLarge'), color: color ?? c.textPrimary, fontVariant: ['tabular-nums'] }}>
      {children}
    </Text>
  );
}

/** One-line text input (names, words); numbers go to Field. */
export function TextField(props: Omit<TextInputProps, 'style'>) {
  const c = useColors();
  return (
    <TextInput
      {...props}
      style={{ borderWidth: 1, borderColor: c.border, borderRadius: radius.sm, padding: spacing.sm, fontSize: textStyle('headline').fontSize, color: c.textPrimary }}
    />
  );
}
