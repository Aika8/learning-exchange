# clients/mobile — «Ветрило»

Expo SDK 58 + React Native + TypeScript strict (ADR-0010). A plain learning bank and broker: real finance terms only,
it knows nothing about the game. Design: `docs/design/` (tokens copied to `src/theme/tokens.json`, a test keeps them equal).

## Run
1. Backend: `make dev` at the repo root (http://localhost:8080).
2. Here: `npm install`, then
   - iOS simulator: `npx expo start --ios` (needs Xcode; the simulator reaches the backend at `localhost`);
   - Android emulator: set `EXPO_PUBLIC_API_URL=http://10.0.2.2:8080`, then `npx expo start --android`;
   - phone with Expo Go: `EXPO_PUBLIC_API_URL=http://<your-mac-ip>:8080 npx expo start`;
   - browser (react-native-web): `npx expo start --web` → http://localhost:8081.

## Screens (M1)
`src/app/`: `login` (dev login by name, language switch), `home` (S01: cash balance, accounts), `instrument`
(S03 + S04: last price, order book with spread, my open orders, trades tape, Buy/Sell → order ticket with fee and total),
`settings` (S10b: ru/en switch, log out).

## Screens (M2a, M2b)
- `fx` (currency exchange), `deposits` (savings, rule of 72), `statement`; Invest tab now lists every instrument from
  `GET /instruments` with real names from `/bff/mobile/catalogue`, shows «Торги остановлены» when `tradingOpen` is false,
  and links a STOCK to its company card and a BOND to its bond screen.
- `company?id=…` — company card from `/bff/mobile/companies/{id}`: key metrics (price, EPS TTM, P/E, debt/profit,
  dividend yield), last report vs consensus with surprise, earnings calendar and past reports, dividends, insider trades,
  a candle chart from `/instruments/{id}/candles` drawn with Views (no chart library) with dividend ex-dates marked,
  and the red «Отчёт сегодня ночью — риск гэпа для твоего стопа» banner when the BFF sends `gapWarning`.
- `calendar` (from «Ещё») — central bank (policy, inflation, real and deposit rates, next decision and consensus, regime)
  and the economic calendar with done/scheduled and consensus vs actual.
- `bonds` and `bonds?id=…` (from «Ещё» or the Invest tab) — YTM always shown, modified duration, coupons, rating, status.
- `real` (tab «Реальный мир») — real quotes with source, time and a «образец данных» badge, base rate with decisions,
  paper («учебные») positions: open (with `Idempotency-Key`) and close, P&L.
- Pure helpers in `src/m2b.ts` (gap-warning rule, chart scaling, ×100 ratios, idempotency keys), tested in `test/m2b.test.mjs`.
  POSTs that create something (orders, stops, deposits, paper positions) send an `Idempotency-Key`.

## Generated screens (ADR-0042)
- `ask` («Спросить», from home) — a question in your own words → `POST /bff/mobile/genui` → a screen of known blocks
  (summary, list, chart, button, text) filled by the server with your data. Unknown block types are skipped; buttons
  only navigate to the screens listed in `src/genui.ts`. Pure rules in `src/genui.ts` (`test/genui.test.mjs`),
  drawing in `src/components/GenUi.tsx`.

## Code map
- `src/api/schema.d.ts` — generated from `api/openapi.yaml` (`npm run gen:api`); never edit.
- `src/api/client.ts` (openapi-fetch + bearer token), `src/api/socket.ts` (WebSocket channels, auto-resubscribe).
- `src/store/session.ts` — Zustand (token, language), persisted in AsyncStorage.
- `src/i18n/{ru,en}.json` — every UI string; `src/money.ts` — integer minor units, no floats.
- `src/config.ts` + `app.json` — product name, bundle ids and API URL in one place.

## Look and components (ADR-0044)
- Tokens: `docs/design/tokens.json` → `src/theme/tokens.json` → `src/theme/theme.ts` (`useColors()`, `spacing.*`,
  `textStyle()`, `radius.*`). Parts: `src/components/ui.tsx` (+ `Field.tsx`). Screens compose parts; they write no
  colours and, once moved, no bare sizes (`test/design-tokens-used.test.mjs`; add a screen to its list when you move it).
- See it without a simulator or backend: `npm run storybook` → http://localhost:6006. Stories: `src/components/ui.stories.tsx`
  (the catalogue — reuse before you draw something new), `src/stories/screens.stories.tsx` (screens on fixed data from
  `src/stories/fixtures.ts`). Agents: the Storybook MCP is at http://localhost:6006/mcp while it runs.
- Screenshot check: `npm run visual` compares every story (light and dark, 390×844) with `visual/__screenshots__`.
  When it fails, `node visual/sheet.mjs <out.png>` draws before | difference | after. A change you meant:
  `npm run visual:update`, look at the pictures, and list the visible change for Aika in the PR. Pictures are made on
  macOS; not in CI yet.
- The live app: `make dev PORT=8091 JOURNAL=memory` at the root, then
  `EXPO_PUBLIC_API_URL=http://localhost:8091 npx expo start --web --port 8191`; look with a browser, Playwright or
  agent-device (`agent-device open http://localhost:8191/login --platform web`; on react-native-web use selectors such as
  `'role=button label="…"'`, refs may fail). Natively with agent-device once Xcode/adb exist. Stop both when done.

## Tests
- `npm test`: i18n keys equal in ru/en and every `t('…')` key exists; tokens equal the design file and are used
  (no colour literals; moved screens use no bare sizes); `money.ts` equals the web client's; M2b helpers
  (`test/m2b.test.mjs`); `tsc --noEmit`.
- E2E: `.maestro/skeleton.yaml` (Maestro) — written, not yet run in CI (needs a simulator and Maestro installed).
