import { useEffect, useState, type ReactNode } from 'react';
import { View } from 'react-native';
import { SafeAreaProvider } from 'react-native-safe-area-context';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import type { Decorator, Preview } from '@storybook/react-native-web-vite';
import i18n from '../src/i18n/i18n';
import { useColors } from '../src/theme/theme';
import { setPath } from './mocks/expo-router';

// Every story gets what the app's root layout gives (safe area, query cache, i18n) but no network:
// a story passes the server answers it needs as `parameters.queries` ([queryKey, data] pairs).
const metrics = { frame: { x: 0, y: 0, width: 390, height: 844 }, insets: { top: 0, left: 0, right: 0, bottom: 0 } };

function Seeded({ queries, children }: { queries: [unknown[], unknown][]; children: ReactNode }) {
  const [client] = useState(() => {
    const qc = new QueryClient({ defaultOptions: { queries: { staleTime: Infinity, retry: false, queryFn: () => new Promise(() => {}) } } });
    for (const [key, data] of queries) qc.setQueryData(key, data);
    return qc;
  });
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>;
}

function Background({ children, fill }: { children: ReactNode; fill: boolean }) {
  const c = useColors();
  return <View style={{ backgroundColor: c.bg, padding: fill ? 0 : 16, minHeight: fill ? 844 : undefined }}>{children}</View>;
}

const withApp: Decorator = (Story, ctx) => {
  const lang = (ctx.globals.lang as string | undefined) ?? 'ru';
  const [ready, setReady] = useState(i18n.language === lang);
  useEffect(() => {
    void i18n.changeLanguage(lang).then(() => setReady(true));
  }, [lang]);
  setPath((ctx.parameters.path as string | undefined) ?? '/home');
  if (!ready) return <View />;
  const screen = ctx.parameters.layout === 'fullscreen';
  return (
    <SafeAreaProvider initialMetrics={metrics}>
      <Seeded key={ctx.id + lang} queries={(ctx.parameters.queries as [unknown[], unknown][] | undefined) ?? []}>
        <Background fill={screen}>
          <Story />
        </Background>
      </Seeded>
    </SafeAreaProvider>
  );
};

const preview: Preview = {
  decorators: [withApp],
  globalTypes: {
    lang: { description: 'Language', toolbar: { icon: 'globe', items: ['ru', 'en'], dynamicTitle: true } },
  },
  initialGlobals: { lang: 'ru' },
};

export default preview;
