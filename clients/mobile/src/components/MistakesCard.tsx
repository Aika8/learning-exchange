import { View } from 'react-native';
import { useTranslation } from 'react-i18next';
import { bpsToPercent } from '../finance';
import { groupMistakes, mistakeText, type MistakeEvent } from '../mistakes';
import { spacing } from '../theme/theme';
import { Body, Caption, Card } from './ui';
import { useFmt } from './format';

/** The trading mistakes of the review period, one row per kind: what happened (worded from the latest case), how
 *  often, on which instruments, and when last. Names what happened; never advises. No mistakes → no card. */
export function MistakesCard({ mistakes, currency }: { mistakes: readonly MistakeEvent[]; currency: string }) {
  const { t } = useTranslation();
  const f = useFmt();
  const rows = groupMistakes(mistakes);
  if (rows.length === 0) return null;
  const fmt = { money: (minor: number) => f.money(minor, 2, currency), percent: (bps: number) => bpsToPercent(bps, f.dec) };
  const say = (key: string, values: Record<string, string>) => t(key, values);
  return (
    <Card style={{ gap: spacing.sm }}>
      {rows.map((g) => (
        <View key={g.code} testID={`mistake-${g.code}`} style={{ gap: spacing.xxs }}>
          <Body>{mistakeText(g.latest, say, fmt)}</Body>
          <Caption>
            ×{g.count} · {g.instruments.join(', ')} · {f.when(g.latestAt)}
          </Caption>
        </View>
      ))}
    </Card>
  );
}
