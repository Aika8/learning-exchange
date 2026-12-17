import { useState } from 'react';
import { TextInput, View } from 'react-native';
import { useMutation } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { api, call, type Schemas } from '../api/client';
import { drawable, fallbackKey, langOf, originKey } from '../genui';
import { radius, useColors } from '../theme/theme';
import { Button, Caption, Screen, Title } from '../components/ui';
import { GenUiBlockView } from '../components/GenUi';
import { TabBar } from '../components/TabBar';
import { useErrorText } from '../components/errorText';

const QUICK = ['ask.q.coupons', 'ask.q.balance', 'ask.q.trades'] as const;

/**
 * «Спросить» (ADR-0042): the person asks in their own words, the server answers with a screen made of known blocks
 * filled with their own data. The app draws what it knows and skips the rest.
 */
export default function AskScreen() {
  const c = useColors();
  const { t, i18n } = useTranslation();
  const errText = useErrorText();
  const [question, setQuestion] = useState('');
  const ask = useMutation({
    mutationFn: (q: string) => call(api.POST('/bff/mobile/genui', { body: { question: q, lang: langOf(i18n.language) } })),
  });
  const s: Schemas['GenUiScreen'] | undefined = ask.data;
  const send = (q: string) => {
    if (q.trim()) ask.mutate(q.trim());
  };
  const reason = s ? fallbackKey(s.fallbackReason) : null;

  return (
    <Screen footer={<TabBar />}>
      <Title>{t('ask.title')}</Title>
      <Caption>{t('ask.intro')}</Caption>
      <View style={{ gap: 8 }}>
        {QUICK.map((k) => (
          <Button key={k} testID={`ask-quick-${k.split('.').pop()}`} title={t(k)} color={c.textSecondary} onPress={() => { setQuestion(t(k)); send(t(k)); }} />
        ))}
      </View>
      <TextInput
        testID="ask-question"
        value={question}
        onChangeText={setQuestion}
        placeholder={t('ask.placeholder')}
        maxLength={500}
        multiline
        style={{ borderWidth: 1, borderColor: c.border, borderRadius: radius.sm, padding: 10, fontSize: 16, color: c.textPrimary, backgroundColor: c.surface, minHeight: 60 }}
      />
      <View style={{ flexDirection: 'row' }}>
        <Button testID="ask-send" title={t('ask.send')} disabled={ask.isPending || !question.trim()} onPress={() => send(question)} />
      </View>
      {ask.isPending && <Caption>{t('ask.thinking')}</Caption>}
      {ask.error && <Caption color={c.negative}>{errText(ask.error)}</Caption>}
      {s && (
        <View testID="genui-screen" style={{ gap: 12 }}>
          <Title>{s.title}</Title>
          {drawable(s.blocks).map((b, i) => (
            <GenUiBlockView key={`${i}-${b.kind}`} block={b} index={i} />
          ))}
          <Caption testID="genui-origin">
            {t(originKey(s.origin), { model: s.model ?? '' })}
            {reason ? ` · ${t(reason)}` : ''}
          </Caption>
          <Caption color={c.textSecondary} testID="genui-disclaimer">{s.disclaimer}</Caption>
        </View>
      )}
    </Screen>
  );
}
