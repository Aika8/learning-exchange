import { useState } from 'react';
import { View } from 'react-native';
import { router } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { useErrorText } from '../components/errorText';
import { useQueryClient } from '@tanstack/react-query';
import { api, call } from '../api/client';
import { useSession } from '../store/session';
import { APP_NAME } from '../config';
import { spacing, useColors } from '../theme/theme';
import { Body, Button, ButtonRow, Caption, Card, PracticeChip, Screen, TextField, Title } from '../components/ui';
import { LanguageSwitch } from '../components/LanguageSwitch';

export default function Login() {
  const c = useColors();
  const { t } = useTranslation();
  const errText = useErrorText();
  const qc = useQueryClient();
  const setToken = useSession((s) => s.setToken);
  const [name, setName] = useState('');
  const [error, setError] = useState<unknown>(null);

  const submit = async () => {
    setError(null);
    try {
      const res = await call(api.POST('/auth/dev-login', { body: { name: name.trim() } }));
      qc.clear();
      setToken(res.token);
      router.replace('/home');
    } catch (e) {
      setError(e);
    }
  };

  return (
    <Screen>
      <View style={{ alignItems: 'center', gap: spacing.xs, marginTop: spacing.xxxl, marginBottom: spacing.md }}>
        <Body color={c.primary} bold>⛵</Body>
        <Title>{APP_NAME}</Title>
        <Caption>{t('login.subtitle')}</Caption>
        <PracticeChip />
      </View>
      <Card style={{ gap: spacing.sm }}>
        <Title>{t('login.title')}</Title>
        <Caption>{t('login.name')}</Caption>
        <TextField testID="login-name" value={name} onChangeText={setName} autoCapitalize="words" autoCorrect={false} onSubmitEditing={submit} />
        <ButtonRow>
          <Button testID="login-submit" title={t('login.submit')} onPress={submit} disabled={!name.trim()} />
        </ButtonRow>
        <Caption>{t('login.hint')}</Caption>
        {error != null && <Caption color={c.negative}>{errText(error)}</Caption>}
      </Card>
      <LanguageSwitch />
    </Screen>
  );
}
