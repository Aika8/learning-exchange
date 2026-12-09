import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { expect, test } from '@playwright/test';

// Every story, in light and dark, must look like its reference picture in visual/__screenshots__.
// A change you meant: `npm run visual:update`, then look at the new pictures before committing them.
type Entry = { id: string; type: string; title: string; name: string };
const index = JSON.parse(readFileSync(join(__dirname, '../storybook-static/index.json'), 'utf8')) as { entries: Record<string, Entry> };
const stories = Object.values(index.entries).filter((e) => e.type === 'story');

for (const scheme of ['light', 'dark'] as const) {
  test.describe(scheme, () => {
    test.use({ colorScheme: scheme });
    for (const s of stories) {
      test(`${s.title} / ${s.name}`, async ({ page }) => {
        await page.goto(`/iframe.html?id=${s.id}&viewMode=story`);
        await page.locator('#storybook-root > *').first().waitFor();
        await page.waitForLoadState('networkidle');
        await expect(page).toHaveScreenshot(`${s.id}--${scheme}.png`, { fullPage: true });
      });
    }
  });
}
