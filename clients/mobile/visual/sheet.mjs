// Before | difference | after, side by side, for every story the screenshot check failed on.
// Usage: after a failing `npm run visual`, `node visual/sheet.mjs <out.png>`; open the picture and judge the change.
import { readdirSync, readFileSync } from 'node:fs';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { chromium } from '@playwright/test';

const results = fileURLToPath(new URL('../test-results/', import.meta.url));
const out = process.argv[2] ?? 'visual-diff.png';
const img = (p) => `data:image/png;base64,${readFileSync(p).toString('base64')}`;
const rows = readdirSync(results, { withFileTypes: true })
  .filter((d) => d.isDirectory())
  .flatMap((d) => {
    const files = readdirSync(join(results, d.name));
    const base = files.find((f) => f.endsWith('-expected.png'))?.replace('-expected.png', '');
    return base ? [{ name: base, dir: join(results, d.name), base }] : [];
  })
  .sort((a, b) => a.name.localeCompare(b.name));
if (rows.length === 0) throw new Error('no failed screenshots in test-results/');

const cell = (label, src) => `<figure><figcaption>${label}</figcaption><img src="${src}"></figure>`;
const html = `<body style="margin:0;padding:16px;font:14px system-ui;background:#fff">${rows
  .map((r) => `<h3>${r.name}</h3><div style="display:flex;gap:12px">${cell('before', img(join(r.dir, `${r.base}-expected.png`)))}${cell('difference', img(join(r.dir, `${r.base}-diff.png`)))}${cell('after', img(join(r.dir, `${r.base}-actual.png`)))}</div>`)
  .join('')}<style>img{width:300px;border:1px solid #ccc}figure{margin:0}</style></body>`;

const browser = await chromium.launch();
const page = await browser.newPage({ viewport: { width: 980, height: 800 } });
await page.setContent(html);
await page.screenshot({ path: out, fullPage: true });
await browser.close();
console.log(out);
