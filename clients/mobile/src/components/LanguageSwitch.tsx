import { useTranslation } from 'react-i18next';
import { switchValue } from '../i18n/pick';
import { useSession } from '../store/session';
import { spacing } from '../theme/theme';
import { Caption, Card, Segmented } from './ui';

/** Runtime language switch (ADR-0014): the store change is observed by i18n, and every screen re-renders. */
export function LanguageSwitch() {
  const { t, i18n } = useTranslation();
  const setLang = useSession((s) => s.setLang);
  return (
    <Card style={{ gap: spacing.xs }}>
      <Caption>{t('settings.language')}</Caption>
      <Segmented
        testIDPrefix="lang"
        value={switchValue(i18n.language)}
        onChange={(l) => {
          setLang(l);
          void i18n.changeLanguage(l);
        }}
        options={[
          { value: 'ru', label: t('settings.ru') },
          { value: 'en', label: t('settings.en') },
        ]}
      />
    </Card>
  );
}
