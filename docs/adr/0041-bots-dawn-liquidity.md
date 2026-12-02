# 0041. Make the market maker quote wider and thinner at dawn of each sim day

- Status: Proposed
- Date: 2026-12-02
- Pattern(s): Strategy (ADR-0007), Clock abstraction (ADR-0006), parameter object from config

## Context
The field guide's lessons A1 ("the spread is the cost of hurrying, a thin book moves on small orders") and A2 ("the day
has phases: a thin book before the open with wide spreads…"), and mistakes B4 (ignoring liquidity) and B5 (chasing an
early rise), all need a market whose liquidity changes with the time of day (`docs/teaching/field-guide-lessons.md`).
Today every market maker quotes the same spread and size all day, so "you bought at dawn and paid N more in spread
than at noon" can never happen, and the "spread by time of day" measure (LE-399) would always read flat.

Forces:
- ADR-0007: bots are ordinary API clients with no privileges. They may know only what a person can know — public
  data and the clock — and act only through `TradingService`.
- ADR-0006 and CLAUDE.md: time comes from the simulation `Clock`, never the wall clock; same seed + same clock →
  same market (`bots.yaml`).
- The sim already has a day: the bank day, `exchange.savings.day-millis` of simulation time, public through
  `TradingService.savingsProduct().dayMillis()`. `EconomySchedule` counts its days from the economy's `epoch`
  (`epoch + n × dayMillis`). A second, different "day" for the bots would make dawn disagree with report days and
  coupons.
- Decided without Aika on 2026-11-26 (author's option a, `DECISIONS.md`, "Dawn liquidity"): wider and thinner quotes
  at the start of the day, ADR first.

## Decision
**Dawn is the first quarter of each sim day.** A moment `t` is at dawn when
`(t − epoch) mod dayMillis < dayMillis / 4`, with the same `epoch` and `dayMillis` that `EconomySchedule` uses. The
bots read `dayMillis` from the public savings product and the epoch the same public way the rest of the sim sees it
(the first `MarketRegimeChanged`, published at the epoch); if the implementation finds a simpler public read of the
same two numbers, it uses that and notes it in `DECISIONS.md`. `t` is the simulation clock the `BotRunner` already
holds — never the wall clock.

**At dawn every market maker quotes K× its spread and 1/K of its size:**
- `halfSpread` becomes `K × halfSpread` (so the best bid/ask gap is K× the daytime one, give or take the existing
  0–2 minor-unit jitter); `step` between its own levels and the number of `levels` stay as they are;
- the quantity per level becomes `max(1, q / K)`, where `q` is the quantity it would quote in the day (integer
  division, whole units);
- inventory skew and the fair value it quotes around are unchanged;
- it draws exactly the same random numbers in the same order at dawn as in the day, so a seeded run stays
  reproducible and the rest of the bots' random streams do not shift.

**K comes from `bots.yaml`**: one top-level key `dawnFactor` (an integer ≥ 1), default **3** when absent; `1`
switches dawn off. It applies to every `market-maker` bot; per-bot overrides are not added until a lesson needs them.

**Where it lives.** `MarketView` gains the day phase (dawn or not), computed by the bots' side from the clock — the
same place it already gets prices, its orders and money. `MarketMaker.decide` reads it. No other strategy changes:
noise, momentum and the rest keep trading as before, so at dawn they meet a thin, wide book — which is the lesson.
Implemented by LE-401 in `backend/bots` and `bots.yaml`; no contract, engine or journal change.

## Why this and not the alternatives
| Alternative | Why not (now) |
|---|---|
| Close the market before an "open" and run an opening auction | A new engine mechanic, a contract change and a journal change for one lesson; dawn liquidity shows A1/A2 with none of that. Can come later as its own ADR. |
| Fewer quote levels at dawn instead of a smaller size | Changes the number of random draws, so every seeded market after the first dawn diverges from today's; size per level gives the same "thin book" with no shift |
| A smooth curve (spread falling through the morning) | Harder to see and to measure in a review; a step at one quarter of the day is easy to explain and to test |
| Let the engine or the exchange widen quotes at dawn | Bots would get a privilege and the engine would need a clock (ADR-0006, ADR-0007) |
| A separate "trading day" length for the bots | A second day that disagrees with report days, coupons and deposits; the bank day already exists and is public |
| Make every bot aware of dawn | Not needed for the lessons; the maker is the one who supplies liquidity, others just meet it |

## Pros
- A1, A2, B4 and B5 become felt and measurable: the spread paid at dawn vs at noon is a real number in the review.
- Small and local: one view field, one strategy, one config key; bots stay ordinary clients.
- Deterministic: same seed + same clock → same quotes; `dawnFactor: 1` gives exactly today's market.

## Risks and costs
- With the demo bank day of 60 000 sim ms, dawn lasts 15 sim seconds — about 30 bot steps at speed ×1, but a
  quarter of a real second at ×60. It may be hard to notice at high speed. Noticed when a client shows the spread
  by time of day; then the day length is a config question, not a change to this ADR.
- A thin book moves on small orders: noise market orders at dawn will make bigger price jumps and move the last price
  away from fair value for a while. Intended (A1), but watch charts and the momentum bots for runaway loops;
  `dawnFactor: 1` turns it off.
- Makers earn more per trade but trade less at dawn; inventory limits and skew still apply.
- A reader may expect "dawn" to mean "before an open". There is no open yet; `DECISIONS.md` already keeps B5 as LE-057
  built it until there is one.

## How to explain it (teaching note)
"The market maker is a Strategy that reads the clock like any client: in the first quarter of the day it widens its
spread and shrinks its size, because nobody wants to carry risk when the day's news is still unknown. Nothing in the
exchange changes — the same orders, the same fees — and the trade-off is a step you can test instead of a curve you
can only describe."
