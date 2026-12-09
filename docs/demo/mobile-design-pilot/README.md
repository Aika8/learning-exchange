# «Ветрило»: agents see the UI (ADR-0044) — pilot evidence, 2026-12-09

| Picture | What it shows |
|---|---|
| `before-after-screens.png` | Login, Home, Settings in light and dark: before the move onto tokens, the pixel difference, after. Made by `node clients/mobile/visual/sheet.mjs` from the failing screenshot check. |
| `storybook.png` | The web Storybook (react-native-web-vite) with the Home screen on fixed data. |
| `agent-device-home.png`, `agent-device-settings-ru.png`, `agent-device-instrument.png`, `agent-device-session.log` | The real app on the web build driven by **agent-device** 0.21.47 (`--platform web`, dark system theme): log in as «Agent», open «Ещё», switch to Russian, back home, «Купить или продать». The log has every command and its answer, failures included. |
| `live-home.png`, `live-settings.png`, `live-instrument.png` | The real app on the web build, driven by Playwright: logged in as a new user against an own backend (`make dev PORT=8091 JOURNAL=memory`), live balances and order book. |

## Visible changes to approve
1. **Login**: the block with the boat, name, subtitle and badge — 8 pt between lines instead of 6, 40 pt from the top instead of 48.
2. **Home**: in the balance card 8 pt between the label row and the amount instead of 6; in the accounts card 12 pt between rows instead of 14.
3. **Every button**: 8 pt inner side padding and centred text. Seen only where a label wraps: Settings «Экономический календарь» was left-aligned and touched the edges; now centred with a margin.

Why: the spacing now comes from the 4-pt scale of `docs/design/tokens.json` (6 and 14 are not on it).

## Found while driving the app
- **Tab bar had no accessibility role**: agent-device (and a screen reader) saw the six tabs as plain text and had to tap
  by coordinates. Now `tablist` / `tab` with the translated name and the selected state (`src/components/TabBar.tsx`);
  pixels unchanged (screenshot check 22/22). Fixed in PR #346. `agent-device-session-after-fix.log`: `click 'role=tab label="Инвестиции"'`.
- **Invest screen, «Encountered two children with the same key»**: the same trade reached the app twice. Cause, on the
  server (`MarketDataHub`): the snapshot sent on subscribe reads the trades the market already has, while their events
  can still wait in the hub's inbox; the next tick sent them again. Fixed there in its own PR #348, so the web client's tape is fixed too:
  each client gets only trade ids above what it was already sent on that channel
  (`backend/app/src/test/java/app/ws/MarketDataHubTradesOnceTest.java` fails on the old code). It is a timing race:
  not reproduced on purpose in the app; `agent-device-instrument-after.png` is 20 s on Invest after the fix, no warning.
