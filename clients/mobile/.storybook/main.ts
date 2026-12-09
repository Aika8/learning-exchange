import { fileURLToPath } from 'node:url';
import type { StorybookConfig } from '@storybook/react-native-web-vite';

// ADR-0044: the component catalogue agents look at. Runs on the web through react-native-web, so it needs no
// simulator; the Expo-only modules the app imports are swapped for small stand-ins (./mocks).
const mock = (name: string) => fileURLToPath(new URL(`./mocks/${name}.ts`, import.meta.url));

const config: StorybookConfig = {
  stories: ['../src/**/*.stories.@(ts|tsx)'],
  addons: ['@storybook/addon-mcp'],
  core: { disableTelemetry: true },
  framework: { name: '@storybook/react-native-web-vite', options: {} },
  viteFinal: async (cfg) => {
    cfg.resolve ??= {};
    cfg.resolve.alias = {
      ...(cfg.resolve.alias as Record<string, string> | undefined),
      'expo-router': mock('expo-router'),
      'expo-localization': mock('expo-localization'),
      'expo-constants': mock('expo-constants'),
    };
    return cfg;
  },
};

export default config;
