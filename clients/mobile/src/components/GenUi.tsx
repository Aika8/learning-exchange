import { useState } from 'react';
import { Text, View } from 'react-native';
import { router } from 'expo-router';
import { useTranslation } from 'react-i18next';
import type { TFunction } from 'i18next';
import { columns, type Drawable, type GenRow } from '../genui';
import { scaleOf } from '../statement';
import { formatMinor } from '../money';
import { type as typo, useColors } from '../theme/theme';
import { Body, Button, Caption, Card } from './ui';
import { useFmt } from './format';

const CHART_HEIGHT = 120;

/**
 * Draws one block of a generated screen (ADR-0042) with the app's own components. The data was filled by the server;
 * this only formats it. Buttons navigate; nothing here places an order.
 *
 * Pattern: Interpreter — each block kind maps to one native component.
 */
export function GenUiBlockView({ block, index }: { block: Drawable; index: number }) {
  const c = useColors();
  const { t, i18n } = useTranslation();
  const f = useFmt();
  const money = (v: number, asset: string) => `${formatMinor(v, scaleOf(asset), i18n.language)} ${asset}`;
  const id = `genui-${index}-${block.kind}`;

  switch (block.kind) {
    case 'summary':
      return (
        <Card style={{ gap: 4 }}>
          {block.title && <Caption>{block.title}</Caption>}
          <Text testID={id} style={{ fontSize: typo.numericLarge.size, lineHeight: typo.numericLarge.lineHeight, fontWeight: '600', color: c.textPrimary, fontVariant: ['tabular-nums'] }}>
            {money(block.amount.value, block.amount.asset)}
          </Text>
        </Card>
      );
    case 'list':
      return (
        <Card style={{ gap: 10 }}>
          {block.title && <Caption>{block.title}</Caption>}
          {block.rows.length === 0 && <Body color={c.textSecondary}>{t('ask.empty')}</Body>}
          {block.rows.map((r, i) => (
            <View key={i} testID={`${id}-row`} style={{ flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', gap: 8 }}>
              <View style={{ flexShrink: 1 }}>
                <Body bold>{r.label}</Body>
                <Caption>{rowDetail(r, t, f.when)}</Caption>
              </View>
              {r.amount && <Body bold num>{money(r.amount.value, r.amount.asset)}</Body>}
            </View>
          ))}
        </Card>
      );
    case 'chart':
      return <ChartCard id={id} title={block.title} points={block.points} label={(v) => money(v, block.asset)} />;
    case 'button':
      return (
        <View style={{ flexDirection: 'row' }}>
          <Button testID={id} title={block.title} color={c.accent} onPress={() => router.push(block.route as never)} />
        </View>
      );
    case 'text':
      return (
        <Card>
          <Text testID={id} style={{ color: c.textPrimary, fontSize: 16, lineHeight: 22 }}>{block.text}</Text>
        </Card>
      );
  }
}

function rowDetail(r: GenRow, t: TFunction, when: (ms: number) => string): string {
  const parts: string[] = [];
  if (r.side) parts.push(t(`ask.side.${r.side === 'SELL' ? 'SELL' : 'BUY'}`));
  if (r.qty != null) parts.push(t('ask.qty', { count: r.qty }));
  if (r.at != null) parts.push(when(r.at));
  return parts.join(' · ');
}

function ChartCard({ id, title, points, label }: { id: string; title: string | null; points: { at: number; value: number }[]; label: (v: number) => string }) {
  const c = useColors();
  const { t } = useTranslation();
  const [width, setWidth] = useState(0);
  const heights = columns(points, CHART_HEIGHT);
  const gap = 2;
  const w = points.length > 0 ? Math.max(1, (width - gap * (points.length - 1)) / points.length) : 0;
  const values = points.map((p) => p.value);
  return (
    <Card style={{ gap: 6 }}>
      {title && <Caption>{title}</Caption>}
      {points.length === 0 ? (
        <Body color={c.textSecondary}>{t('ask.empty')}</Body>
      ) : (
        <>
          <Caption>{label(Math.max(...values))}</Caption>
          <View testID={id} onLayout={(e) => setWidth(e.nativeEvent.layout.width)} style={{ height: CHART_HEIGHT, flexDirection: 'row', alignItems: 'flex-end', gap }}>
            {heights.map((h, i) => (
              <View key={i} style={{ width: w, height: h, backgroundColor: c.primary, borderTopLeftRadius: 2, borderTopRightRadius: 2 }} />
            ))}
          </View>
          <Caption>{`${label(Math.min(...values))} · ${t('ask.days', { count: points.length })}`}</Caption>
        </>
      )}
    </Card>
  );
}
