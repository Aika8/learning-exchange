import { defineConfig, devices } from '@playwright/test';

// Needs the backend: run `make dev` first. Vite is started here if it is not running yet.
// E2E_API_URL: the backend to test against (default: Vite's own default, http://localhost:8080); it is handed to the
// dev server as VITE_API_URL. CHROME_PATH: a Chrome/Chromium binary to use instead of Playwright's downloaded one
// (the cloud has one, so nothing is downloaded). See docs/backlog/reports/e2e-cloud.md.
const apiUrl = process.env.E2E_API_URL;
const chromePath = process.env.CHROME_PATH;

export default defineConfig({
  testDir: 'e2e',
  timeout: 30_000,
  use: { baseURL: 'http://localhost:5173', screenshot: 'only-on-failure' },
  projects: [
    {
      name: 'chromium',
      use: {
        ...devices['Desktop Chrome'],
        ...(chromePath ? { launchOptions: { executablePath: chromePath } } : {}),
      },
    },
  ],
  webServer: {
    command: 'npm run dev',
    url: 'http://localhost:5173',
    reuseExistingServer: true,
    env: apiUrl ? { VITE_API_URL: apiUrl } : {},
  },
});
