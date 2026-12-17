import { View } from 'react-native';
import { useTranslation } from 'react-i18next';
import { useErrorText } from '../components/errorText';
import type { Schemas } from '../api/client';
import { formatR } from '../finance';
import { useSessionReview } from '../hooks';
import { groupLabelKey, groupTestId, rText, signTone, type GroupBy } from '../review';
import { useColors } from '../theme/theme';
import { Body, Caption, Card, Screen, Title } from '../components/ui';
import { Line } from '../components/Field';
import { TabBar } from '../components/TabBar';
import { MistakesCard } from '../components/MistakesCard';
import { useFmt } from '../components/format';

/** Session review (M2c): my orders grouped by the mood and market state I noted in the journal, with the average R. */
export default function ReviewScreen() {
  const c = useColors();
  const { t } = useTranslation();
  const errText = useErrorText();
  const f = useFmt();
  const q = useSessionReview();
  const r = q.data;
  const R = (x: number | null | undefined) => rText(x, (v) => formatR(v, f.dec));
  const rColor = (x: number | null | undefined) => c[signTone(x)];

  const group = (g: Schemas['ReviewGroup'], prefix: GroupBy) => (
    <View key={g.key} testID={groupTestId(g.key, prefix)} style={{ flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', gap: 8 }}>
      <View style={{ flex: 1 }}>
        <Body>{t(groupLabelKey(g.key, prefix))}</Body>
        <Caption>
          {t('review.orders', { count: g.orders })} · {t('review.wins', { count: g.wins })} · {f.money(g.result, 2, r?.currency ?? 'SPARK')}
        </Caption>
      </View>
      <Body bold num color={rColor(g.avgRx100)}>
        {R(g.avgRx100)}
      </Body>
    </View>
  );

  return (
    <Screen footer={<TabBar />}>
      <Title>{t('review.title')}</Title>
      <Caption>{t('review.intro')}</Caption>
      {!r && <Caption color={q.error ? c.negative : undefined}>{q.error ? errText(q.error) : '…'}</Caption>}
      {r && (
        <>
          <Card style={{ gap: 6 }}>
            <Line label={t('review.total')} value={String(r.orders)} />
            <Line label={t('review.annotated')} value={String(r.annotated)} />
            <Line label={t('review.winsLabel')} value={String(r.wins)} />
            <Line label={t('review.result')} value={f.money(r.result, 2, r.currency)} color={rColor(r.result)} testID="review-result" />
            <Line label={t('review.expectancy')} value={R(r.expectancyRx100)} color={rColor(r.expectancyRx100)} testID="review-expectancy" />
            <Caption>{t('review.rHint')}</Caption>
          </Card>
          <MistakesCard mistakes={r.mistakes} currency={r.currency} />
          <Title>{t('review.byMood')}</Title>
          <Card style={{ gap: 10 }}>
            {r.byMood.length === 0 ? <Caption>{t('review.empty')}</Caption> : r.byMood.map((g) => group(g, 'mood'))}
          </Card>
          <Title>{t('review.byMarketState')}</Title>
          <Card style={{ gap: 10 }}>
            {r.byMarketState.length === 0 ? <Caption>{t('review.empty')}</Caption> : r.byMarketState.map((g) => group(g, 'marketState'))}
          </Card>
        </>
      )}
      <Caption>{t('app.notAdvice')}</Caption>
    </Screen>
  );
}
