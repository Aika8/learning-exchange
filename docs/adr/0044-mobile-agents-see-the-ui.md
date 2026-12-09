# 0044. «Ветрило»: agents see the UI they build — tokens through components, a Storybook on the web, screenshot checks

- Status: Proposed
- Date: 2026-12-09
- Pattern(s): Design tokens (single source of truth), Component catalogue, Golden-file (snapshot) testing, Ratchet

## Context
Agents' front-end work on the mobile app looked poor. Two reasons: an agent could not *see* the running app, and there
was no shared set of parts, so each screen invented its own paddings and sizes (≈150 bare numbers in `src/app` and
`src/components`). Aika decided (2026-12-09) that agents should change front end and design and check the result
themselves, without her generating pictures by hand. A parallel pilot runs in her `wardrobe` repo (same Expo stack),
so the approach should transfer.

What exists (checked):
- **Tokens already exist**: `docs/design/tokens.json` (colours light/dark, type scale, 4-pt spacing, radii, touch
  target) is the design's source; `clients/mobile/src/theme/tokens.json` is a copy kept equal by
  `test/tokens.test.mjs`; `src/theme/theme.ts` types it. Components in `src/components/ui.tsx` use it partly; screens
  mostly write numbers.
- **This Mac has no Xcode and no Android SDK** (`xcode-select -p` → Command Line Tools only; no `adb`). A native
  simulator or emulator cannot run here today. The app does run on the web (`react-native-web`, `npx expo start --web`).
- Storybook 11 offers two ways for React Native: `@storybook/react-native` (on device; needs reanimated, gesture
  handler and bottom sheet in the app, visible only inside a running simulator) and `@storybook/react-native-web-vite`
  (a normal web Storybook that renders RN components through react-native-web). `@storybook/addon-mcp` gives agents a
  catalogue of components and stories over MCP for web Storybooks; the on-device one has an experimental `/mcp` too.

## Decision
Adopt now (b), (c), (d) — all of them work on the web, so they need nothing installed on the machine beyond npm
dev-dependencies of `clients/mobile`. (a) waits for Aika's yes and Xcode.

1. **(b) Tokens, one source.** `docs/design/tokens.json` stays the only source; nothing new is created next to it.
   `theme.ts` adds what screens need to *use* it: named spacing steps `spacing.xxs…xxxl` (the 4-pt scale),
   `textStyle(variant)` (size, line height, weight of a type step) and `scrim` (the sheet backdrop, before written
   twice). `src/components/ui.tsx` is where tokens become parts: `Screen`, `Card`, `Title`/`Body`/`Caption`,
   `Button`, `ButtonRow`, `Segmented`, `Chips`, `Divider`, `BigNumber`, `TextField`, `PracticeChip` (+ `Field`/`Line`).
   **Screens compose parts and tokens; only components may tune a size inside themselves.**
   Checked by `test/design-tokens-used.test.mjs`: no colour literal in any `.tsx` (colours only via `useColors()`), and
   no bare size in the screens already moved (`login`, `home`, `settings`, `LanguageSwitch`). The list only grows (a
   ratchet), so the rest of the app moves screen by screen without a big-bang rewrite.
2. **(c) Storybook on the web** — `@storybook/react-native-web-vite` + `@storybook/addon-mcp`, config in
   `clients/mobile/.storybook/`. Stories: `src/components/ui.stories.tsx` (the catalogue) and
   `src/stories/screens.stories.tsx` (whole screens with fixed data from `src/stories/fixtures.ts`, seeded into the
   query cache, so no backend). Expo-only modules (`expo-router`, `expo-localization`, `expo-constants`) are replaced
   by small stand-ins in `.storybook/mocks/`. A toolbar switches ru/en; the OS theme switches light/dark.
   Run: `npm run storybook` → http://localhost:6006 (MCP at `/mcp` when the addon supports it; see Risks).
3. **(d) Screenshot check, local** — Playwright (the version `clients/web` already uses) opens every story of the
   built Storybook in light and dark at 390×844 and compares with the pictures in `clients/mobile/visual/__screenshots__`.
   `npm run visual` checks, `npm run visual:update` rewrites; after a failure `node visual/sheet.mjs out.png` draws
   before | difference | after for each changed story. Not in CI yet (`.github/` is not touched here): pictures are
   made on macOS and fonts render differently on Linux, so CI needs its own set first.
4. **(a) agent-device** (callstack, MIT): adopt for the *native* app once Aika says yes and Xcode (or Android
   platform tools) is installed — `npm i -g agent-device`, run as `agent-device mcp`. Until then agents see the running
   app on the web build: Expo web + the Claude built-in browser or Playwright, against an own backend on 8091.

## Why this and not the alternatives
| Alternative | Why not (now) |
|---|---|
| agent-device first | Drives iOS only with Xcode, Android only with adb — neither is on this Mac; on the web it wraps another browser tool, which we already have (Playwright, the built-in browser). Next step once Xcode is there: it is the only option that sees the *native* render. |
| On-device Storybook (`@storybook/react-native`) | Adds reanimated, gesture handler and bottom sheet to the app and shows stories only inside a simulator we cannot run. Its MCP is experimental. Revisit together with agent-device. |
| A second theme (styled-components, Tamagui, NativeWind) | A token file and a theme already exist; a second one is exactly what we must not create. A styling library is a costly-to-reverse switch for 30 screens for little gain. |
| Figma MCP | Figma is not open to us; the design lives as HTML canvases in `docs/design/canvas/`. |
| Penpot MCP | Would make agents *draw* in another tool, then copy by hand; the goal is to see the real components. |
| Playwright on the Expo web build (whole app) for regression | Needs a backend and bots: prices move, so pictures differ every run. Stories with fixed data are deterministic. Kept for *looking* at the live app, not for checking. |
| Loki / Chromatic / Storybook test-runner | Chromatic is a paid cloud service; Loki and the test-runner add more tools for what 30 lines of Playwright do. |

## Pros
- An agent can see every part and every moved screen without a simulator or backend, in seconds (`npm run visual`
  runs 22 pictures in ~5 s after a ~2 s build).
- Visible change is explicit: a failing picture and a before/after sheet, which Aika can approve or reject.
- Tokens are enforced by a test, not by review.

## Risks and costs
- **The web is not the native render.** Fonts, shadows and safe areas differ on iOS/Android. Mitigation: agent-device
  when Xcode exists; until then a native check stays manual.
- **Pictures are tied to macOS fonts.** On another OS every picture fails. Noticed at once; fix with an OS-specific
  set when CI comes.
- **Storybook stand-ins can drift** from the real `expo-router` API (a screen using a new router function fails to
  build in Storybook). Noticed by `npm run build-storybook`.
- **Storybook MCP on react-native-web-vite** is not documented as supported; whether `/mcp` answers is checked in the
  pilot report, not promised here.
- +68 npm dev-dependencies in `clients/mobile` (Storybook, Vite, Playwright); nothing in the app bundle.

## How to explain it (teaching note)
Design tokens are a single source of truth for the look; a component catalogue makes reuse cheaper than invention; a
golden-file test turns "does it still look right?" into a diff a person approves. The trade-off: we check the web
render, which is close to but not the native one — chosen because it runs anywhere in seconds.
