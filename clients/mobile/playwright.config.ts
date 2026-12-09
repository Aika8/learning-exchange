import { defineConfig } from '@playwright/test';

// ADR-0044: screenshot check of the Storybook stories. Reference pictures are made on macOS (fonts differ per OS);
// CI will need its own set before it runs there.
const PORT = 6107;

export default defineConfig({
  testDir: './visual',
  snapshotPathTemplate: '{testDir}/__screenshots__/{arg}{ext}',
  fullyParallel: true,
  reporter: [['list']],
  expect: { toHaveScreenshot: { maxDiffPixelRatio: 0.001, animations: 'disabled', caret: 'hide' } },
  use: { baseURL: `http://127.0.0.1:${PORT}`, viewport: { width: 390, height: 844 }, deviceScaleFactor: 2, locale: 'ru-RU' },
  webServer: { command: `node visual/serve.mjs`, env: { PORT: String(PORT) }, url: `http://127.0.0.1:${PORT}/index.json`, reuseExistingServer: false },
});
