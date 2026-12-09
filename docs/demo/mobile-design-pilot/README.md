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

## Found while driving the app (not fixed here — follow-ups)
- **Tab bar has no accessibility role**: agent-device (and a screen reader) sees the six tabs as plain text; it had to tap by coordinates. `src/components/TabBar.tsx`.
- **Invest screen, dev warning «Encountered two children with the same key»** (13 times, red toast in `agent-device-instrument.png`): a list on that screen repeats a key — the trades tape (`key={tr.tradeId}`) is the likely one. It was there before this change.
