# 0042. Generative UI in «Ветрило»: the model picks blocks and sources, the server fills the data

- Status: Proposed
- Date: 2026-12-09
- Pattern(s): Port & Adapter, Whitelist validation (allow-list), Chain of responsibility (planner → keyword planner →
  text answer), Backend-for-Frontend, Interpreter (the client renders a small declarative screen language)

## Context
The player asks a question in their own words («какие купоны мне придут в этом месяце?»). A fixed screen for each such
question does not scale, and a text answer is worse than a list with dates and amounts. "Generative UI" lets a language
model *compose* a screen from known parts. The risk in a finance app is that the model invents numbers, shows another
person's data, tells the person to buy something, or makes a button do something no screen does. This ADR is also the
prototype Aika may show at work (a bank), so the boundaries must be ones a bank would accept.

What the app already has (checked in the code): balances (`TradingService.balances`), holdings by asset with the last
price (`balances` + `lastPrice`), the coupon calendar (`calendar(from, to)`, kind `COUPON`, amount per unit), bonds,
statement lines (`statement`, kind `TRADE`), daily candles (`candles`). A bank day is `exchange.savings.day-millis` of
simulation time (60 000, DECISIONS.md), so "a month" is 30 bank days, not a calendar month.

## Decision
**The model chooses *what* to show, the code decides *what it says*.**

1. The app sends `POST /api/v1/bff/mobile/genui` `{question, lang}`. The BFF asks a `ScreenPlanner` for a **plan**: a
   screen title and up to 6 blocks, each naming a block type and a data **source** with parameters — never a value.
2. The plan is **validated** against the catalog (allow-list). Anything not on it rejects the whole plan.
3. Every text the model wrote (screen title, block titles, button labels) goes through `AdviceGuard`; a hit rejects
   the plan.
4. The server **resolves** each source by calling our own application services with the caller's account id (from the
   bearer token, never from the model) and returns the screen with real data (integer minor units).
5. The app renders the blocks with its own native components. A block type it does not know is skipped. A button only
   navigates to an existing screen; nothing on a generated screen places an order or moves money.

**Block catalog (what the model may use)**

| Block | Needs | Renders |
|---|---|---|
| `summary` | a source of shape MONEY | one big amount with a caption |
| `list` | a source of shape ROWS | rows: label, amount or quantity, date |
| `chart` | a source of shape SERIES | daily closes as dots between the labelled lowest and highest close, drawn with Views (no chart library) |
| `button` | a `target` screen (+ `instrument` for `instrument`, `company`, `bonds`) | navigation only |

The server may add one more block the model cannot pick: `text` (the fallback answer).

**Source allow-list**

| Source | Shape | Params | Resolved from |
|---|---|---|---|
| `account.balance` | MONEY | — | cash `SPARK` available + reserved (`balances`) |
| `portfolio.positions` | ROWS | — | every non-cash balance > 0 with its instrument's last price |
| `coupons.upcoming` | ROWS | `days` 1–365, default 30 | `calendar(now, now + days × bank day)` kind COUPON on bonds I hold; expected amount = per-unit coupon × units held |
| `coupons.total` | MONEY | `days` | the sum of the above |
| `trades.recent` | ROWS | `limit` 1–20, default 10 | my statement lines of kind TRADE, newest first |
| `price.history` | SERIES | `instrument` (must be listed) | the last 30 daily candles' closes |

Button targets: `home`, `statement`, `bonds`, `instrument`, `company`, `deposits`, `calendar`, `funds`, `review`,
`assistant` — the screens the app already has.

**What goes to the model:** the static system prompt and the catalog (cached), then only the question text and the
language. No balances, names, account ids or dates: periods are relative ("this month" = `days: 30`), so the model
needs no date, and nothing personal leaves the server. Data never travels to the model at all — the model sees the
*shape* of the screen, the person sees the numbers.

**Call shape (Anthropic Messages API, through the one existing client of ADR-0013):** one tool `render_screen` with a
strict JSON schema whose enums come from the catalog class (one source of truth for prompt, schema and validator);
`tool_choice: auto` with `disable_parallel_tool_use` and a system prompt that says to always call the tool. A forced
`tool_choice` (`any`/`tool`) would be the textbook choice, but the current Opus and Sonnet models reject it with a 400,
and the model is configurable (`genui.model`, default `claude-haiku-5-5`); "no tool call" is simply one more fallback
case. Haiku 5.5 thinks by default and thinking counts toward `max_tokens`, so the cap is 2048, not a tight one. The system prompt and the tool definition carry a `cache_control` breakpoint (prompt caching): they are the same
for every question, and only the question follows them.

**Fallback (Chain of responsibility):** Claude planner (when `ANTHROPIC_API_KEY` is set) → keyword planner (rules,
ru/en, offline, also what runs in tests and without a key) → text answer by the existing assistant (ADR-0013,
`FallbackAssistant`). Each step is tried when the one before returns nothing, throws, times out (10 s) or produces a
plan that fails validation. A question that asks for advice (`AdviceGuard.asksForAdvice`) never reaches a planner and
gets the assistant's guarded text answer. The response says which step answered (`origin`: `CLAUDE`, `RULES`,
`TEXT`) and why it fell back (`fallbackReason`), so the app and the eval can tell.

Code: `backend/application/src/main/java/application/genui/` (catalog, plan, validator, resolver, keyword planner,
service — framework-free), `backend/app/src/main/java/app/genui/` (Claude adapter, wiring, controller),
`clients/mobile/src/genui.ts` (pure render rules) and `src/app/ask.tsx` (the screen).

**How it looks** (keyword planner on a local server, 2026-12-09; the Claude planner fills the same blocks):
[coupons, ru](0042/1-coupons-ru.jpg) · [portfolio and cash, ru](0042/2-portfolio-ru.jpg) ·
[price chart and trades, en](0042/3-chart-trades-en.jpg). A chart draws closes as dots between the labelled lowest
and highest close, not bars from zero, so a 1% move does not look like a doubling; a holding's or a trade's amount is
labelled as a per-unit price, never shown as if it were the row's total.

**Eval (real API, on demand, not in CI):** `GENUI_EVAL=1 ANTHROPIC_API_KEY=… ./gradlew :backend:app:test --tests
app.genui.GenUiEvalTest -i` — 15 questions → expected sources and parameters; the test fails below 13/15. Not run yet (no key when this was written).

## Why this and not the alternatives
| Alternative | Why not (now) |
|---|---|
| The model writes the whole screen with the numbers in it | Hallucinated amounts in a finance app, and the person's data would have to be sent to the model. The model only names sources; numbers come from code (same rule as ADR-0013) |
| The model returns HTML/JSX (MCP Apps style `ui://` resources in an iframe) | Executable UI from a model inside a bank app; not native; a webview inside React Native; harder to review. MCP Apps fits a chat host showing a third-party widget, not our own app showing our own data |
| Adopt A2UI 1.0 as the wire format | A2UI is the closest public protocol and we copy its two key ideas: a trusted **component catalog** the client owns, and **components separate from the data model** (here: the model writes components, the server writes the data). But A2UI is built for an *agent* streaming surfaces to a client (createSurface / updateComponents / updateDataModel / deleteSurface, bidirectional calls, several catalogs), and its renderer is for Lit/Angular/Flutter, not React Native. Our case is one request → one finished screen, four component types. A2UI-shaped, our own 4-block schema: smaller to validate and to teach. If a second app or an agent host appears, map `summary/list/chart/button` to an A2UI catalog — the shapes are compatible by design |
| The model calls our data tools itself (tool loop) and then composes | More round trips, the model would see the person's data, and cost/latency grow per question. Planning without data is enough for "which blocks" |
| Fixed screens only + a keyword router | That is our fallback (keyword planner). It cannot handle wording it does not know; the LLM can |

## Pros
- The model never sees personal data and never produces a number the person reads.
- Allow-list validation is simple and fully unit-tested; an unknown thing is rejected, not "best-effort" rendered.
- Works without a key (keyword planner → text) and in CI; the real-API eval runs only on demand.
- The pitch at work maps 1:1: catalog = design-system components, sources = existing APIs, guard = compliance check.

## Risks and costs
- **Cost** (Haiku 5.5, $0.10 / $0.50 per M tokens): system + tool ≈ 1.5K tokens, cached after the first call (reads
  ≈ 0.1×); question ≈ 50 tokens; output ≈ 150–300 tokens → about **$0.0002 per question**, ~$0.2 per thousand. The
  eval set (15 questions) costs well under a cent. Noticed by: the Console usage of the `learning-exchange` workspace.
- **Latency:** one model call, ≈ 1–3 s on Haiku, timeout 10 s, then the offline fallbacks (milliseconds). The app shows
  a spinner and the fallback reason.
- **The model picks the wrong source** (e.g. trades for "coupons"): the data is still true, just not what was asked.
  Measured by the eval set (`GenUiEvalTest`, ≈15 questions → expected sources), run by hand with a key.
- **Prompt injection in the question:** the question is data inside `<question>`; the worst it can do is pick other
  allowed blocks of the *same person's* data. No source can take an account id, and no action can move money.
- **Strict tool schema features** differ by model; if the API rejects the schema the planner fails and the keyword
  planner answers. Noticed by `origin != CLAUDE` in the eval.

## How to explain it (teaching note)
"The model is a layout engine, not a data source. It answers with a plan — which of our components, fed by which of
our APIs — and the server checks the plan against an allow-list, fills it with the person's real numbers and the app
draws it natively. If anything is off, we fall back to rules and then to text, and buttons only ever navigate."
