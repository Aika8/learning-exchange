# Intake log

Written by `scripts/backlog/backlog.py intake` (GitHub Actions, daily): which proposals entered the queue and why the others wait for Aika.

## 2026-11-25
- accepted: AUTO-20261125-1 ← docs/backlog/proposals/2026-11-25-analyst.md#1 «Property: every trade is at the resting order's price»
- accepted: AUTO-20261125-2 ← docs/backlog/proposals/2026-11-25-analyst.md#2 «ArchUnit: bots never reach the ledger, the accounts or the clock control»
- accepted: AUTO-20261125-3 ← docs/backlog/proposals/2026-11-25-analyst.md#3 «Property: the bare order book is deterministic»
- accepted: AUTO-20261125-4 ← docs/backlog/proposals/2026-11-25-analyst.md#4 «Market data: a trade queued before a tick goes out in that tick»
- accepted: AUTO-20261125-5 ← docs/backlog/proposals/2026-11-25-user.md#1 «Mobile: a readable message for every refusal code, and a test that keeps it so»
- left for Aika: docs/backlog/proposals/2026-11-25-user.md#2 «Web: a readable message for every refusal code, and a test that keeps it so»: daily cap of 5 reached
- left for Aika: docs/backlog/proposals/2026-11-25-user.md#3 «Assistant: say what "spread" and "result against the last price" mean the first time they appear»: daily cap of 5 reached
- left for Aika: docs/backlog/proposals/2026-11-25-user.md#4 «Assistant: when asked "what is X?", say plainly that it explains your numbers, not words»: daily cap of 5 reached
- left for Aika: docs/backlog/proposals/2026-11-25-user.md#5 «Game: refusals and Mara's lines say where to go, not only what is missing»: daily cap of 5 reached
- left for Aika: docs/backlog/proposals/2026-11-25-user.md#6 «Glossary: the terms the app and game already use but never define»: daily cap of 5 reached

## 2026-11-26
- accepted: AUTO-20261126-1 ← docs/backlog/proposals/2026-11-26-analyst.md#1 «Assistant: «explain why…» and «what is my result?» are not questions about a word»
- accepted: AUTO-20261126-2 ← docs/backlog/proposals/2026-11-26-analyst.md#2 «Glossary: every name finds its own term, and no definition reads as advice»
- accepted: AUTO-20261126-3 ← docs/backlog/proposals/2026-11-26-analyst.md#3 «The game's Python tests run in CI through the data check»
- accepted: AUTO-20261126-4 ← docs/backlog/proposals/2026-11-26-user.md#1 «Game: Mara's first lines say «financial cushion» and «capital» next to «provisions» and «treasury»»
- accepted: AUTO-20261126-5 ← docs/backlog/proposals/2026-11-26-user.md#2 «Game: the goals say what «cargo» and «sailing» mean in real words»
- accepted: AUTO-20261126-6 ← docs/backlog/proposals/2026-11-26-user.md#3 «Game: the old sailor's spread lesson matches what the app counts»
- accepted: AUTO-20261126-7 ← docs/backlog/proposals/2026-11-26-user.md#4 «Game: Olva's lines give the real word for «Counters» and «ledger», and en says «Quiet Mooring» everywhere»
- accepted: AUTO-20261126-8 ← docs/backlog/proposals/2026-11-26-user.md#5 «Mobile: a limit order says what it does, like the market order already does»
- accepted: AUTO-20261126-9 ← docs/backlog/proposals/2026-11-26-user.md#6 «Mobile: ru and en name the same thing, and the currency tab is not called «Exchange»»
- accepted: AUTO-20261126-10 ← issue#113#1 «Session review and its mistakes come from one sequencer call»
- accepted: AUTO-20261126-11 ← docs/backlog/tech-debt/2026-11-27-LE-405-1.md#1 «Make the session review use the one-bank-day "after a loss" window»

## 2026-11-27
- accepted: AUTO-20261127-1 ← docs/backlog/proposals/2026-11-27-analyst.md#1 «Assistant: «А что такое спред?» and «Can you explain spread?» are term questions again»
- accepted: AUTO-20261127-2 ← docs/backlog/proposals/2026-11-27-analyst.md#2 «ArchUnit: the engine also never reads ZonedDateTime/OffsetDateTime/LocalTime now, Math.random, ThreadLocalRandom, SecureRandom or UUID.randomUUID»
- accepted: AUTO-20261127-3 ← docs/backlog/proposals/2026-11-27-analyst.md#3 «ArchUnit: money is never a double in the API DTOs and the bots either»
- accepted: AUTO-20261127-4 ← docs/backlog/proposals/2026-11-27-analyst.md#4 «ArchUnit: production code never calls the five-sim-minute overloads of TradingMistakes.find»
- accepted: AUTO-20261127-5 ← docs/backlog/proposals/2026-11-27-analyst.md#5 «Assistant cache: an answer the template gave because Claude failed is not kept»
- accepted: AUTO-20261127-6 ← docs/backlog/proposals/2026-11-27-analyst.md#6 «Assistant cache: two identical questions at the same moment reach the delegate once»
- accepted: AUTO-20261127-7 ← docs/backlog/proposals/2026-11-27-user.md#1 «Login with a Cyrillic name works: the dev token is ASCII»
- accepted: AUTO-20261127-8 ← docs/backlog/proposals/2026-11-27-user.md#2 «Depositing an asset nobody trades is refused»
- accepted: AUTO-20261127-9 ← docs/backlog/proposals/2026-11-27-user.md#3 «Mobile: the order ticket shows what you have, and an old refusal goes away when you change the order»
- accepted: AUTO-20261127-10 ← docs/backlog/proposals/2026-11-27-user.md#4 «Mobile: a filled order says how much was bought and where its price is»
- accepted: AUTO-20261127-11 ← docs/backlog/proposals/2026-11-27-user.md#5 «Game: while sailing, the goal says how to come back, not «sail out» again»
- accepted: AUTO-20261127-12 ← docs/backlog/proposals/2026-11-27-user.md#6 «Game: the first-order goal says what an order is»
- accepted: AUTO-20261127-13 ← docs/backlog/proposals/2026-11-27-user.md#7 «Mobile: the currency account is not counted in «шт.»»
- accepted: AUTO-20261127-14 ← docs/backlog/proposals/2026-11-27-user.md#8 «Mobile: the trade-journal example is not trader jargon»
- not taken (not a small checkable task): docs/backlog/tech-debt/2026-11-27-LE-410-1.md#1 «Make WebSocketTest's trade message arrive reliably (the flake is back)»: not size S

## 2026-11-28
- accepted: AUTO-20261128-1 ← docs/backlog/proposals/2026-11-28-analyst.md#1 «Market data: a failing book snapshot or one broken client does not drop the tick's trades for everyone»
- accepted: AUTO-20261128-2 ← docs/backlog/proposals/2026-11-28-analyst.md#2 «WebSocket: a Cyrillic name's token opens its own account channel, encoded or not»
- accepted: AUTO-20261128-3 ← docs/backlog/proposals/2026-11-28-analyst.md#3 «ArchUnit: the application core and the bots never read the wall clock or unseeded randomness»
- accepted: AUTO-20261128-4 ← docs/backlog/proposals/2026-11-28-analyst.md#4 «Web: the generated API types of both clients match api/openapi.yaml»
- accepted: AUTO-20261128-5 ← docs/backlog/proposals/2026-11-28-analyst.md#5 «Web: ru and en have the same placeholders and complete plural forms»
- accepted: AUTO-20261128-6 ← docs/backlog/proposals/2026-11-28-analyst.md#6 «Mobile: an asset's decimals live in one place and agree with the server»
- accepted: AUTO-20261128-7 ← docs/backlog/proposals/2026-11-28-analyst.md#7 «Web: an asset's decimals agree with the server»
- accepted: AUTO-20261128-8 ← docs/backlog/proposals/2026-11-28-analyst.md#8 «Health: the event count stays right when the journal is read again after appends»
- accepted: AUTO-20261127-15 ← docs/backlog/tech-debt/2026-11-28-LE-031-1.md#1 «Give the mobile screens one balance lookup»
- not taken (not a small checkable task): issue#155#1 «Mobile: one helper for "is the locale Russian"»: description empty or longer than ~1500 tokens
- accepted: AUTO-20261127-16 ← issue#157#1 «Market data: close the session of a client the hub drops, so it reconnects»
- accepted: AUTO-20261128-9 ← issue#163#1 «MarketDataHub.write: serialize outside the send-failure catch»
- accepted: AUTO-20261128-10 ← issue#165#1 «Place the English canvases S05–S08 on the design canvas»
- accepted: AUTO-20261128-11 ← issue#171#1 «Drop trades without an aggressor side before the 2D tape draws them»
- accepted: AUTO-20261128-12 ← docs/backlog/tech-debt/2026-11-29-LE-041-1.md#1 «Drop malformed book levels instead of erroring in the 2D game»
- accepted: AUTO-20261128-13 ← issue#176#1 «Treat a null or non-numeric `ts` / `lastPrice` in a 2D book snapshot as absent instead of erroring»
- accepted: AUTO-20261128-14 ← issue#179#1 «Guard the 2D order form's notional and fee against int64 overflow»
- not taken (not a small checkable task): docs/backlog/tech-debt/2026-11-29-LE-042-1.md#1 «Show why the 2D order form cannot send: wire the balance into OrderDraft»: kind 'feature' is not bug, debt or proposal
- not taken (not a small checkable task): issue#182#1 «SessionFacts: no test pins that unfilled plans stay out of expectancy on a mixed day»: description empty or longer than ~1500 tokens

## 2026-11-29
- accepted: AUTO-20261129-1 ← docs/backlog/proposals/2026-11-29-analyst.md#1 «2D game: the market stream opens again after the server closes it»
- accepted: AUTO-20261129-2 ← docs/backlog/proposals/2026-11-29-analyst.md#2 «2D game: a trade whose price or quantity is not a whole number is dropped, not truncated»
- accepted: AUTO-20261129-3 ← docs/backlog/proposals/2026-11-29-analyst.md#3 «Market data: a client the hub drops is logged at WARN with its cause»
- not taken (not a small checkable task): issue#188#1 «Run the ADR index check in make test / CI»: path Makefile is protected, visual, or build/test/contract configuration; path .github/workflows/ is protected, visual, or build/test/contract configuration; description empty or longer than ~1500 tokens
- not taken (not a small checkable task): issue#204#1 «Write the Maven mirror init script even on the setup-env fast path»: path scripts/cloud/setup-env.sh is protected, visual, or build/test/contract configuration
- not taken (not a small checkable task): docs/backlog/tech-debt/2026-11-27-AUTO-20261127-8-1.md#1 «List the 404 answer of POST /me/deposits in the contract»: path api/openapi.yaml is protected, visual, or build/test/contract configuration
- not taken (not a small checkable task): docs/backlog/tech-debt/2026-11-30-AUTO-20261127-8-2.md#1 «Cloud setup: the fast path skips the Gradle Maven mirror»: path scripts/cloud/setup-env.sh is protected, visual, or build/test/contract configuration
- accepted: AUTO-20261129-4 ← issue#212#1 «Do not take a lone politeness word after «объясни»/«explain» as the asked term»
- not taken (not a small checkable task): issue#214#1 «Make game3d GUT fail when a test script does not load»: path Makefile is protected, visual, or build/test/contract configuration
- accepted: AUTO-20261129-5 ← docs/backlog/tech-debt/2026-11-28-LE-022-1.md#1 «Split the captain fuzz of test_world_walk.gd into one test per island»
- not taken (not a small checkable task): docs/backlog/tech-debt/2026-11-30-LE-022-2.md#1 «Declare docs/lore as an input of backend/app's test task»: path backend/app/build.gradle is protected, visual, or build/test/contract configuration
- accepted: AUTO-20261129-6 ← issue#216#1 «Market data: a book snapshot that failed is retried on the next tick, not lost until the next change»

## 2026-11-30
- accepted: AUTO-20261130-1 ← docs/backlog/proposals/2026-11-30-analyst.md#1 «AdviceGuard: «It’s time to buy» with a typographic apostrophe is advice too»
- accepted: AUTO-20261130-2 ← docs/backlog/proposals/2026-11-30-analyst.md#2 «Assistant: «What’s a spread?» typed with a typographic apostrophe is a term question»
- accepted: AUTO-20261130-3 ← docs/backlog/proposals/2026-11-30-analyst.md#3 «Assistant: «Объясни, что такое спред» and «Explain what a spread is» get the definition»
- accepted: AUTO-20261130-4 ← docs/backlog/proposals/2026-11-30-analyst.md#4 «Mobile: the achievements screen does not name the game (intent 02: the app knows nothing about the game)»
- accepted: AUTO-20261130-5 ← docs/backlog/proposals/2026-11-30-analyst.md#5 «Web: English has no Cyrillic and Russian is not left in English, like mobile»
- accepted: AUTO-20261130-6 ← docs/backlog/proposals/2026-11-30-analyst.md#6 «DECISIONS: LE-092 names all five existing tests it edited»
- accepted: AUTO-20261130-7 ← docs/backlog/proposals/2026-11-30-analyst.md#7 «"Pattern:" comments of six classes link their ADR»
- accepted: AUTO-20261130-8 ← docs/backlog/proposals/2026-11-30-user.md#1 «Web stop form: warn before a stop that fires at once or sells more than I hold»
- accepted: AUTO-20261130-9 ← docs/backlog/proposals/2026-11-30-user.md#2 «Mobile stop ticket: the same warnings before a stop that fires at once or sells more than I hold»
- accepted: AUTO-20261130-10 ← docs/backlog/proposals/2026-11-30-user.md#3 «Web and mobile: «placed» does not show a state that is already stale»
- accepted: AUTO-20261130-11 ← docs/backlog/proposals/2026-11-30-user.md#4 «Web margin: leverage starts at ×1, not at the maximum»
- accepted: AUTO-20261130-12 ← docs/backlog/proposals/2026-11-30-user.md#5 «Web margin: the preview of a short says the bank lends the coins, not SPARK»
- accepted: AUTO-20261130-13 ← docs/backlog/proposals/2026-11-30-user.md#6 «Web and mobile: «not open» and «not yours» do not say «заявка» about a deposit or a position»
- accepted: AUTO-20261130-14 ← docs/backlog/proposals/2026-11-30-user.md#7 «Game: the trade plan says what ATR is, and the Anchor says what its limit is»
- not taken (not a small checkable task): issue#222#1 «Run the game3d tools' Python unit tests in CI»: path Makefile is protected, visual, or build/test/contract configuration
- not taken (not a small checkable task): issue#223#1 «check_data: take the island tongue catalogues from one place»: description empty or longer than ~1500 tokens
- accepted: AUTO-20261129-7 ← docs/backlog/tech-debt/2026-11-29-LE-044-1.md#1 «Make WebSocketTest wait for the trade instead of a fixed 3 s window»
- accepted: AUTO-20261130-15 ← issue#234#1 «game3d: check talk/amber keys against where they are loaded, not only that a row exists»
- accepted: AUTO-20261130-16 ← issue#236#1 «Bound the question length inside TemplateAssistant so its regexes cannot overflow the stack»
- accepted: AUTO-20261130-17 ← docs/backlog/tech-debt/2026-11-28-LE-026-1.md#1 «Stop the Gradle daemon that `make dev` leaves behind after `make stop`»
- accepted: AUTO-20261130-18 ← issue#241#1 «Rate-limit the warn log of a book snapshot that keeps failing»
- accepted: AUTO-20261130-19 ← docs/backlog/tech-debt/2026-12-01-AUTO-20261129-6-1.md#1 «Make the Index Isle fountain coin test independent of wall-clock timing»
- not taken (not a small checkable task): issue#245#1 «Run the teaching-index link check in CI»: path Makefile is protected, visual, or build/test/contract configuration; path .github/workflows/ci.yml is protected, visual, or build/test/contract configuration
- not taken (not a small checkable task): issue#246#1 «Assistant: «Explain what this is» gets «I don't know that word» after the nested-question peel»: description empty or longer than ~1500 tokens
- accepted: AUTO-20261130-20 ← docs/backlog/tech-debt/2026-12-01-AUTO-20261130-3-1.md#1 «Keep everyday nested questions («explain what this is», «что значит этот результат») ordinary»
- not taken (not a small checkable task): issue#250#1 «Unit-test the docs checker scripts and run them in make test»: path Makefile is protected, visual, or build/test/contract configuration

## 2026-12-01
- accepted: AUTO-20261201-1 ← docs/backlog/proposals/2026-12-01-analyst.md#1 «game3d: the «E — open the Exchange» prompt is one CSV cell again, and check_data counts the cells of every row»
- accepted: AUTO-20261201-2 ← docs/backlog/proposals/2026-12-01-analyst.md#2 «2D game: a book level whose price or quantity is not a positive whole number is dropped, like a trade»
- accepted: AUTO-20261201-3 ← docs/backlog/proposals/2026-12-01-analyst.md#3 «Assistant: «Что такое спреды?» and «What is stop-losses?» find the term instead of «I don't know that word»»
- accepted: AUTO-20261201-4 ← docs/backlog/proposals/2026-12-01-analyst.md#4 «game/ and game3d: English has no Cyrillic, and the language switch says «Russian» in English, as in the apps»
- accepted: AUTO-20261201-5 ← docs/backlog/proposals/2026-12-01-analyst.md#5 «make test runs the two docs checkers, through a JUnit test»
- accepted: AUTO-20261201-6 ← docs/backlog/proposals/2026-12-01-analyst.md#6 «Every "Pattern:" comment in the backend links an ADR, and a test keeps it so»
- accepted: AUTO-20261201-7 ← docs/backlog/proposals/2026-12-01-analyst.md#7 «Mobile: the product name in app.json, config.ts and the footer agree, and the Latin spelling lives in config.ts too»
- accepted: AUTO-20261201-8 ← docs/backlog/proposals/2026-12-01-analyst.md#8 «DECISIONS: the AUTO-20261129-6 bullet says how the parked PR landed»
- accepted: AUTO-20261130-21 ← docs/backlog/tech-debt/2026-12-01-AUTO-20261129-7-1.md#1 «Retire WebSocketTest's trade scenario now that WebSocketTradeWaitTest covers it»
- accepted: AUTO-20261201-9 ← docs/backlog/proposals/2026-12-01-user.md#1 «Assistant: a term is found by its abbreviation and its short name — EPS, TER, YTM, ИПН, ETF, «стакан», «депозит», «налог»»
- accepted: AUTO-20261201-10 ← docs/backlog/proposals/2026-12-01-user.md#2 «Glossary: the words of the first screen — share, base and reserve currency, market index, trade journal»
- accepted: AUTO-20261201-11 ← docs/backlog/proposals/2026-12-01-user.md#3 «Glossary: «position», «bid», «ask» and «reserved» get an entry (lore names decided without Aika)»
- accepted: AUTO-20261201-12 ← docs/backlog/proposals/2026-12-01-user.md#4 «Assistant: a newcomer with no orders gets the first step, not a row of zeros»
- accepted: AUTO-20261201-13 ← docs/backlog/proposals/2026-12-01-user.md#5 «Game: the Chronicler and the evening goal say when the review opens»
- accepted: AUTO-20261201-14 ← docs/backlog/proposals/2026-12-01-user.md#6 «Mobile: the order book says which side sells and which side buys»
- accepted: AUTO-20261201-15 ← docs/backlog/proposals/2026-12-01-user.md#7 «Web and mobile: «no opposite orders» and the statement's spread note in plain words»
- accepted: AUTO-20261201-16 ← docs/backlog/proposals/2026-12-01-user.md#8 «Mobile assistant: the screen says it also explains words, and the quick question is not «заплатил»»
- accepted: AUTO-20261130-22 ← docs/backlog/tech-debt/2026-12-01-LE-049-1.md#1 «Add unit tests for the docs checkers in `scripts/docs/`»
- not taken (not a small checkable task): issue#256#1 «Give the scenario and smoke HTTP calls a timeout»: description empty or longer than ~1500 tokens
- accepted: AUTO-20261130-23 ← docs/backlog/tech-debt/2026-12-01-LE-050-1.md#1 «Share one "start a throwaway exchange, run, stop" helper between smoke and scenarios»
- accepted: AUTO-20261130-24 ← docs/backlog/tech-debt/2026-12-01-LE-050-2.md#1 «Let the template assistant answer "what is a stop order?"»
- accepted: AUTO-20261130-25 ← issue#259#1 «Skip a leading demonstrative when looking up a term («что значит этот спред»)»
- not taken (not a small checkable task): issue#261#1 «Assistant: «What is it all about?» still gets «I don't know that word»»: description empty or longer than ~1500 tokens
- accepted: AUTO-20261201-17 ← issue#264#1 «Check that every row of game/i18n/strings.csv has as many cells as its header»
- not taken (not a small checkable task): issue#265#1 «The game's "fractional float is not a minor-unit number" check lives in two places»: description empty or longer than ~1500 tokens
- not taken (not a small checkable task): issue#266#1 «Game: drop a book level or lastPrice that is infinite or too large for an int»: description empty or longer than ~1500 tokens
- not taken (not a small checkable task): issue#268#1 «Assistant: «What are stop orders?» (plural) is not a term question»: description empty or longer than ~1500 tokens
- accepted: AUTO-20261201-18 ← docs/backlog/tech-debt/2026-12-01-LE-393-1.md#1 «Mobile bps helpers print "−0" for a negative fraction that truncates to zero»
- accepted: AUTO-20261201-19 ← issue#271#1 «Engine: one place names the exchange's own accounts»
- accepted: AUTO-20261201-20 ← issue#278#1 «Mobile formatR prints "+0 R" for a positive fraction that truncates to zero»
- not taken (not a small checkable task): issue#280#1 «A failed journal append while running leaves a torn line in the middle of the file»: description empty or longer than ~1500 tokens
- not taken (not a small checkable task): issue#283#1 «Mobile review: signTone colours a fraction that formatR prints as "0 R"»: description empty or longer than ~1500 tokens
- not taken (not a small checkable task): docs/backlog/tech-debt/2026-12-02-LE-300-1.md#1 «Session review does not list B3 (no reason written, no exit planned)»: kind 'feature' is not bug, debt or proposal
- accepted: AUTO-20261201-21 ← issue#288#1 «Parse each journal line once in FileJournal.readAll»
- not taken (not a small checkable task): issue#287#1 «Accept ADR-0040 now that its code has landed»: path docs/adr/0040-journal-torn-tail.md is protected, visual, or build/test/contract configuration; path docs/adr/README.md is protected, visual, or build/test/contract configuration
- accepted: AUTO-20261201-22 ← issue#289#1 «FileJournal: after a failed append, start the next append on a new line»
- not taken (not a small checkable task): issue#290#1 «Accept ADR-0041 now that LE-401 implements it»: path docs/adr/0041-bots-dawn-liquidity.md is protected, visual, or build/test/contract configuration; path docs/adr/README.md is protected, visual, or build/test/contract configuration; description empty or longer than ~1500 tokens

## 2026-12-02
- accepted: AUTO-20261202-1 ← docs/backlog/proposals/2026-12-02-analyst.md#1 «FileJournal: a failed append leaves no half-written line in the file»
- accepted: AUTO-20261202-2 ← docs/backlog/proposals/2026-12-02-analyst.md#2 «Assistant: «What are fees?» and «What are stop orders?» are term questions»
- accepted: AUTO-20261202-3 ← docs/backlog/proposals/2026-12-02-analyst.md#3 «2D game: one whole-number rule for book levels and trades, which also refuses inf and numbers too large for an int»
- accepted: AUTO-20261202-4 ← docs/backlog/proposals/2026-12-02-analyst.md#4 «Smoke and scenario scripts give up on a server that never answers»
- accepted: AUTO-20261202-5 ← docs/backlog/proposals/2026-12-02-analyst.md#5 «Assistant: «What is it all about?» is an ordinary question, not an unknown word»
- accepted: AUTO-20261202-6 ← docs/backlog/proposals/2026-12-02-analyst.md#6 «A journal with dividends, coupons, a default and a fund fee replays as it was written»
- accepted: AUTO-20261202-7 ← docs/backlog/proposals/2026-12-02-analyst.md#7 «Assistant: «Что такое налоги?» finds «налог» — Russian plurals in «-и» after г, к, х, ж, ш, ч, щ»

## 2026-12-03
- accepted: AUTO-20261203-1 ← docs/backlog/proposals/2026-12-03-user.md#1 «Glossary: cryptocurrency («Монета ветра»), trading journal («Судовой журнал») and FOMO get entries»
- accepted: AUTO-20261203-2 ← docs/backlog/proposals/2026-12-03-user.md#2 «Crypto island: say «криптовалюта» and «майнинг» in talks the player can reach»
- accepted: AUTO-20261203-3 ← docs/backlog/proposals/2026-12-03-user.md#3 «Web: the statement for «За всё время» says «с открытия счёта», not «01.01.1970»»
- accepted: AUTO-20261203-4 ← docs/backlog/proposals/2026-12-03-user.md#4 «Mobile and web: a pre-filled price is written the way the user's language writes numbers»
- accepted: AUTO-20261203-5 ← docs/backlog/proposals/2026-12-03-user.md#5 «Race island: the lady in the stands names the real idea — risk per trade»
- accepted: AUTO-20261203-6 ← docs/backlog/proposals/2026-12-03-user.md#6 «Mobile: the mood «FOMO» and «Revenge» say the same as the Russian, in plain words»
- accepted: AUTO-20261203-7 ← docs/backlog/proposals/2026-12-03-user.md#7 «Game: the Treasurers' Council has one English name»

## 2026-12-04
- accepted: AUTO-20261204-1 ← docs/backlog/proposals/2026-12-04-user.md#1 «Web and mobile: the gap warning says «ваш стоп», like every other screen, and says what a gap is»
- accepted: AUTO-20261204-2 ← docs/backlog/proposals/2026-12-04-user.md#2 «Mobile: the funds screen says what СЧА is before it shows «СЧА на пай»»
- accepted: AUTO-20261204-3 ← docs/backlog/proposals/2026-12-04-user.md#3 «Web and mobile: the trade journal has one name — «журнал сделок», not «дневник»»
- accepted: AUTO-20261204-4 ← docs/backlog/proposals/2026-12-04-user.md#4 «Mobile «Мой план»: say what «п.п.» means where it first appears»
- accepted: AUTO-20261204-5 ← docs/backlog/proposals/2026-12-04-user.md#5 «Mobile bonds: the fair yield names the same «базовая ставка» as the calendar, and says what the credit spread is»
- accepted: AUTO-20261204-6 ← docs/backlog/proposals/2026-12-04-user.md#6 «Glossary: NAV, rebalancing and DCA get entries (lore names decided without Aika)»
- accepted: AUTO-20261204-7 ← docs/backlog/proposals/2026-12-04-user.md#7 «Mobile calendar: «через 3 банк. дн.» is written out in words»
- accepted: AUTO-20261204-8 ← docs/backlog/proposals/2026-12-04-user.md#8 «Game: the explore goal does not assume the player is a man»
- not taken (not a small checkable task): docs/backlog/tech-debt/2026-12-02-LE-401-1.md#1 «Give the bots a public read of the economy epoch so dawn survives a restart»: path api/openapi.yaml is protected, visual, or build/test/contract configuration
- accepted: AUTO-20261204-9 ← docs/backlog/proposals/2026-12-04-analyst.md#1 «B3: "an exit planned with the entry" is one bank day, not five, like LE-405's "after a loss"»
- accepted: AUTO-20261204-10 ← docs/backlog/proposals/2026-12-04-analyst.md#2 «The generated API types in both clients match api/openapi.yaml»
- accepted: AUTO-20261204-11 ← docs/backlog/proposals/2026-12-04-analyst.md#3 «MoneyTypesTest's cousin: collateral, equity, payouts, revenue and the other money names are never floating-point»
- accepted: AUTO-20261204-12 ← docs/backlog/proposals/2026-12-04-analyst.md#4 «check_data reads the island tongues from IslandTongue instead of hard-coding French»
- not taken (not a small checkable task): issue#302#1 «FileJournal: a non-IO exception mid-batch leaves part of the batch buffered for the next append»: description empty or longer than ~1500 tokens
- not taken (not a small checkable task): issue#303#1 «A failed journal append leaves the running exchange ahead of its journal; later batches are journalled after a gap»: not size S; description empty or longer than ~1500 tokens

## 2026-12-05
- accepted: AUTO-20261205-1 ← docs/backlog/proposals/2026-12-05-analyst.md#1 «ExchangeService stops journalling after a failed append, so the file never holds a gap»
- accepted: AUTO-20261205-2 ← docs/backlog/proposals/2026-12-05-analyst.md#2 «FileJournal: a batch that fails to encode writes nothing, not half a batch on the next append»
- accepted: AUTO-20261205-3 ← docs/backlog/proposals/2026-12-05-analyst.md#3 «Session review lists B3 (no reason written, no exit planned) next to the other mistakes»
- accepted: AUTO-20261205-4 ← docs/backlog/proposals/2026-12-05-analyst.md#4 «Mobile review: signTone takes the sign after truncating, like formatR»
- accepted: AUTO-20261205-5 ← docs/backlog/proposals/2026-12-05-analyst.md#5 «Web: percent, ×100 and R texts truncate a fraction instead of printing "0.0.4"»
- accepted: AUTO-20261205-6 ← docs/backlog/proposals/2026-12-05-analyst.md#6 «Engine: a coupon or a second redemption on a redeemed bond journals nothing»
- accepted: AUTO-20261205-7 ← docs/backlog/proposals/2026-12-05-analyst.md#7 «game3d SessionFacts: a test pins that a plan that never filled stays out of expectancy on a mixed day»
- accepted: AUTO-20261205-8 ← docs/backlog/proposals/2026-12-05-analyst.md#8 «ArchUnit: the trading-mistakes review draws no random numbers and reads no clock port»
- accepted: AUTO-20261205-9 ← docs/backlog/proposals/2026-12-05-analyst.md#9 «Mobile: one helper decides whether the locale is Russian»
- accepted: AUTO-20261205-10 ← docs/backlog/proposals/2026-12-05-user.md#1 «Glossary: short sale, borrow fee and collateral get entries; the stop-out says «обеспечение» like the web»
- accepted: AUTO-20261205-11 ← docs/backlog/proposals/2026-12-05-user.md#2 «Glossary and mobile: the ex-dividend date says who gets the dividend: the holder before the day, not a buyer on it»
- accepted: AUTO-20261205-12 ← docs/backlog/proposals/2026-12-05-user.md#3 «Glossary definitions talk to nobody in particular: no «ты», no «заработал»»
- accepted: AUTO-20261205-13 ← docs/backlog/proposals/2026-12-05-user.md#4 «Short sellers' island: the old man says why the money ran out, and the youth says «акция», not «бумага»»
- accepted: AUTO-20261205-14 ← docs/backlog/proposals/2026-12-05-user.md#5 «Game: the plan goal names the plan the way its window does — «план сделки», not «торговый план»»
- not taken (not a small checkable task): docs/backlog/tech-debt/2026-12-05-AUTO-20261201-22-1.md#1 «A failed journal append leaves the running exchange ahead of its journal»: not size S

## 2026-12-06
- accepted: AUTO-20261206-1 ← issue#317#1 «Refuse writes before the engine applies them once journalling has stopped»

## 2026-12-07
- not taken (not a small checkable task): issue#322#1 «Say in FileJournal and ADR-0040 that the exchange stops journalling after a failed append»: path docs/adr/0040-journal-torn-tail.md is protected, visual, or build/test/contract configuration

## 2026-12-08
- accepted: AUTO-20261208-1 ← docs/backlog/proposals/2026-11-28-user.md#1 «Assistant: a term is found by its abbreviation, its short name and its plural»
- accepted: AUTO-20261208-2 ← docs/backlog/proposals/2026-11-28-user.md#2 «Glossary: the words a newcomer meets on the first screen — share, base and reserve currency, market index, trade journal»
- accepted: AUTO-20261208-3 ← docs/backlog/proposals/2026-11-28-user.md#5 «Assistant: «What are dividends?» is a term question»
- accepted: AUTO-20261208-4 ← docs/backlog/proposals/2026-11-28-user.md#6 «Game: Amber Cliff uses the glossary's words — «финансовая подушка», «the Quay garden», «a guild note»»
- accepted: AUTO-20261208-5 ← docs/backlog/proposals/2026-11-28-user.md#7 «Game: Amber Cliff's money-changer and sailor teach the market right»
- accepted: AUTO-20261208-6 ← docs/backlog/proposals/2026-12-02-user.md#1 «Glossary: «Финансовая пирамида» gets an entry, with the lore name «Золотой билет»»
- accepted: AUTO-20261208-7 ← docs/backlog/proposals/2026-12-02-user.md#2 «Pyramid island: the lesson «Золотой билет — по-настоящему это финансовая пирамида» in the catalogue, tied to the booth talk»
- accepted: AUTO-20261208-8 ← docs/backlog/proposals/2026-12-02-user.md#3 «Fund words: «СЧА» and «премия к СЧА» get glossary entries»
- accepted: AUTO-20261208-9 ← docs/backlog/proposals/2026-12-02-user.md#4 «Words to the captain do not assume a man: «сынок» and «где ещё не был»»
- accepted: AUTO-20261208-10 ← docs/backlog/proposals/2026-12-02-user.md#5 «Index island: the grandfather's «сложный процент» is about a fund, not a deposit»
- accepted: AUTO-20261208-11 ← docs/backlog/proposals/2026-12-06-analyst.md#1 «Contract: every value of the server's public enums is a value the contract knows»
- accepted: AUTO-20261208-12 ← docs/backlog/proposals/2026-12-06-analyst.md#2 «B8 win streak: tests pin the two rules review round 1 chose — a mixed sell order counts by its sum, and the run spans instruments»
- accepted: AUTO-20261208-13 ← docs/backlog/proposals/2026-12-06-analyst.md#3 «2D game: the order form checks the balance and the fee before it sends»
- accepted: AUTO-20261208-14 ← docs/backlog/proposals/2026-12-06-user.md#1 «Web calendar: the rate is «Базовая ставка», as in the glossary, the mobile app and the «Реальный мир» tab»
- accepted: AUTO-20261208-15 ← docs/backlog/proposals/2026-12-06-user.md#2 «Web and mobile bonds: say that time is compressed, so a bond «years» away matures within a day»
- accepted: AUTO-20261208-16 ← docs/backlog/proposals/2026-12-06-user.md#3 «Web calendar: a planned coupon is not shown under «Факт»»
- accepted: AUTO-20261208-17 ← docs/backlog/proposals/2026-12-06-user.md#4 «Web «Реальный мир»: the source and the bank are named in Russian, and past «upcoming» dates say which day they were upcoming on»
- accepted: AUTO-20261208-18 ← docs/backlog/proposals/2026-12-06-user.md#5 «Mobile «Реальный мир»: the same source name in Russian, and upcoming decisions say on which day they were upcoming»
- accepted: AUTO-20261208-19 ← docs/backlog/proposals/2026-12-06-user.md#6 «Web companies: the same words as the glossary and the mobile app, and one line that explains EPS, P/E and the ex-date»
- accepted: AUTO-20261208-20 ← docs/backlog/proposals/2026-12-06-user.md#7 «Mobile company screen: the ex-date says «Дата отсечки», as the glossary and the web»
- accepted: AUTO-20261208-21 ← docs/backlog/proposals/2026-12-06-user.md#8 «Web assistant: the intro says it also explains words, and «ЦБ» is spelled out»
- not taken (not a small checkable task): docs/backlog/proposals/2026-11-28-user.md#3 «Glossary: «position», «bid», «ask» and «reserved» get an entry (lore names decided without Aika)»: same title as a queued task
- not taken (not a small checkable task): docs/backlog/proposals/2026-11-28-user.md#4 «Assistant: a newcomer with no orders gets the first step, not a row of zeros»: same title as a queued task
- not taken (not a small checkable task): docs/backlog/proposals/2026-11-28-user.md#8 «Game: the Chronicler and the evening goal say when the review opens»: same title as a queued task
- not taken (not a small checkable task): docs/backlog/proposals/2026-12-03-analyst.md#1 «Session review lists B3 (no reason written, no exit planned) next to the other mistakes»: same title as a queued task
- not taken (not a small checkable task): docs/backlog/proposals/2026-12-03-analyst.md#2 «Mobile review: signTone takes the sign after truncating, like formatR»: same title as a queued task
- not taken (not a small checkable task): docs/backlog/proposals/2026-12-03-analyst.md#3 «Web: percent, ×100 and R texts truncate a fraction instead of printing "0.0.4"»: same title as a queued task
- not taken (not a small checkable task): docs/backlog/proposals/2026-12-03-analyst.md#4 «Engine: a coupon or a second redemption on a redeemed bond journals nothing»: same title as a queued task
- not taken (not a small checkable task): docs/backlog/proposals/2026-12-03-analyst.md#5 «game3d SessionFacts: a test pins that a plan that never filled stays out of expectancy on a mixed day»: same title as a queued task
- not taken (not a small checkable task): docs/backlog/proposals/2026-12-03-analyst.md#6 «Mobile: one helper decides whether the locale is Russian»: same title as a queued task
- not taken (not a small checkable task): docs/backlog/proposals/2026-12-03-analyst.md#7 «ArchUnit: the trading-mistakes review draws no random numbers and reads no clock port»: same title as a queued task

## 2026-12-09
- accepted: AUTO-20261209-1 ← docs/backlog/proposals/2026-12-07-analyst.md#1 «The doc comment of TemplateAssistant.singulars is attached again, and a test keeps every engine and application doc comment on its declaration»
- accepted: AUTO-20261209-2 ← docs/backlog/proposals/2026-12-07-analyst.md#2 «Journal note: «why» counts characters as the contract does, so 141 emoji are not refused as «longer than 280»»
- accepted: AUTO-20261209-3 ← docs/backlog/proposals/2026-12-07-analyst.md#3 «Noise bot: a test pins its four promises — silent at activity 0, quantity within 1..maxQty, limit prices near the reference and never below 1, market orders priced 0»
- accepted: AUTO-20261209-4 ← docs/backlog/proposals/2026-12-08-analyst.md#1 «Assistant: «What is all this?» and «Что значит всё это?» are ordinary questions, not unknown words»
- accepted: AUTO-20261209-5 ← docs/backlog/proposals/2026-12-08-analyst.md#2 «docs/STATUS.md lists ADR-0040 and ADR-0041 as Proposed, so the ADR index check passes again»
- accepted: AUTO-20261209-6 ← docs/backlog/proposals/2026-12-08-analyst.md#3 «The `Pattern:` comments report is regenerated, since FileJournal now cites ADR-0040 too»
- accepted: AUTO-20261209-7 ← docs/backlog/proposals/2026-12-07-user.md#1 «Web and mobile statement: in English money put on the account is a «Top-up», not a «Deposit»»
- accepted: AUTO-20261209-8 ← docs/backlog/proposals/2026-12-07-user.md#2 «Mobile: the position-size formula says which number you lose — the capital times the risk, not «столько»»
- accepted: AUTO-20261209-9 ← docs/backlog/proposals/2026-12-07-user.md#3 «Mobile stops: the trailing take-profit hint uses the names of its fields and says what «Защитный спред» is»
- accepted: AUTO-20261209-10 ← docs/backlog/proposals/2026-12-07-user.md#4 «Game: the «sail or stay» goal says to leave the Exchange hall first, and that the Chronicler is the other way»
- accepted: AUTO-20261209-11 ← docs/backlog/proposals/2026-12-07-user.md#5 «Game: the silk market keeper has one name in both languages — «The market keeper»»
- accepted: AUTO-20261209-12 ← docs/backlog/proposals/2026-12-07-user.md#6 «Mobile position size: ru and en name the two sides the same way — «Покупка (лонг)» / «Long (buy)»»
- accepted: AUTO-20261209-13 ← docs/backlog/proposals/2026-12-08-user.md#1 «Mobile company card: P/E before the first report says «—», not «нет прибыли»»
- accepted: AUTO-20261209-14 ← docs/backlog/proposals/2026-12-08-user.md#2 «Game: while sailing, the goal says «вернись в Гавань», not «реши: выйти в рейс или остаться»»
- accepted: AUTO-20261209-15 ← docs/backlog/proposals/2026-12-08-user.md#3 «Mobile home: the currency account shows an amount of AMBER, not «AMBER · 0 шт.»»
- accepted: AUTO-20261209-16 ← docs/backlog/proposals/2026-12-08-user.md#4 «Mobile and web: the take-profit + stop order has one name, without «TP + SL» and «OCO»»
- accepted: AUTO-20261209-17 ← docs/backlog/proposals/2026-12-08-user.md#5 «Mobile company card: the dividend dates use the glossary's names — «Дата отсечки», «Дата фиксации»»
- accepted: AUTO-20261209-18 ← docs/backlog/proposals/2026-12-08-user.md#6 «Mobile position size: the Russian side buttons say «лонг» and «шорт», like the English»
- accepted: AUTO-20261209-19 ← docs/backlog/proposals/2026-12-08-user.md#7 «Mobile and web: «Защитный спред» on the take-profit form says what it is»
- accepted: AUTO-20261209-20 ← docs/backlog/proposals/2026-12-08-user.md#8 «Game: the first-order goal says that a limit order may wait in the book»
- not taken (not a small checkable task): docs/backlog/tech-debt/2026-12-09-AUTO-20261205-2-1.md#1 «Make TrainTest independent of a real docs/backlog/PAUSE in the checkout»: path scripts/backlog/test_backlog.py is protected, visual, or build/test/contract configuration
- accepted: AUTO-20261209-21 ← issue#342#1 «Web bpsPercent: keep the sign of a negative value under 1 % and use one minus sign»
- accepted: AUTO-20261209-22 ← docs/backlog/proposals/2026-12-09-analyst.md#1 «Assistant and «Спросить»: the 500-character question limit counts characters, as the contract does»
- accepted: AUTO-20261209-23 ← docs/backlog/proposals/2026-12-09-analyst.md#2 «The teaching index points at MarketDataHub in a form its link checker can resolve»
- accepted: AUTO-20261209-24 ← issue#361#1 «Assistant: «What is all of this?» is an ordinary question, not an unknown word»
- accepted: AUTO-20261209-25 ← issue#360#1 «Assistant: «What are all these spreads?» defines the term like «What are these spreads?»»
- accepted: AUTO-20261209-26 ← docs/backlog/proposals/2026-12-09-user.md#1 «Assistant: a question with two terms defines both — «плечо и стоп-аут», «spread and fee», «difference between X and Y»»
- accepted: AUTO-20261209-27 ← docs/backlog/proposals/2026-12-09-user.md#2 «Glossary: «Лонг» and «Брокер» get entries — the words a newcomer from Kazakhstan already hears»
- accepted: AUTO-20261209-28 ← docs/backlog/proposals/2026-12-09-user.md#3 «Glossary: duration spells out «процентный пункт» and the direction; insider buys say why they mean more; P/E's lore name names nobody unknown»
- accepted: AUTO-20261209-29 ← docs/backlog/proposals/2026-12-09-user.md#4 «Race and crypto islands: the stop words give the real term and the lore name, and the aviator says «доход от работы»»
- accepted: AUTO-20261209-30 ← docs/backlog/proposals/2026-12-09-user.md#5 «Game: the explore goal stays doable after every island has been seen»
- not taken (not a small checkable task): issue#367#1 «Pin the instrument filter of ExitPlan's carried-rule count»: not size S; description empty or longer than ~1500 tokens

## 2026-12-10
- accepted: AUTO-20261210-1 ← issue#369#1 «Pin the owner filters of ExitPlan's deposit and redemption cases»
- accepted: AUTO-20261210-2 ← issue#370#1 «Pin the payout kind, redemption owner and deposit-onto-holding cases of ExitPlan»
- not taken (not a small checkable task): docs/backlog/tech-debt/2026-12-09-LE-306-1.md#1 «Make the automerge train tests independent of the repo's real PAUSE file»: path scripts/backlog/test_backlog.py is protected, visual, or build/test/contract configuration
- not taken (not a small checkable task): issue#378#1 «Keep top-of-book snapshots so ILLIQUID and B4 can compare with the usual spread»: description empty or longer than ~1500 tokens
- not taken (not a small checkable task): issue#379#1 «Assistant: «What are all of these spreads?» defines the term like «What are these spreads?»»: description empty or longer than ~1500 tokens
- accepted: AUTO-20261210-3 ← issue#391#1 «Share one lower-median helper between TradingMistakes and RiskByRegime»
- accepted: AUTO-20261210-4 ← docs/backlog/proposals/2026-12-10-user.md#1 «Session review: one buy order filled at several prices is not «averaging down»»
- accepted: AUTO-20261210-5 ← docs/backlog/proposals/2026-12-10-user.md#2 «Web and mobile: «no opposite orders» also covers a book that is too thin for the size»
- accepted: AUTO-20261210-6 ← docs/backlog/proposals/2026-12-10-user.md#3 «Game: Mara's approval says the Anchor is only written in the plan, and gets placed in the hall»
- accepted: AUTO-20261210-7 ← docs/backlog/proposals/2026-12-10-user.md#4 «Glossary: «Диверсификация» gets an entry (lore name decided without Aika)»
- accepted: AUTO-20261210-8 ← docs/backlog/proposals/2026-12-10-user.md#5 «Index island: the father says what TER is and what the «quarter» is of; the lady says what she waits for»
- accepted: AUTO-20261210-9 ← docs/backlog/proposals/2026-12-10-user.md#6 «Web and mobile: «leverage not allowed» says when the instrument has leverage, but not this much»
- accepted: AUTO-20261210-10 ← issue#402#1 «Stop the advice guard flagging praise of the player's own "investment plan"»
- accepted: AUTO-20261210-11 ← issue#406#1 «Let the assistant find a term by the abbreviation in its brackets»
- accepted: AUTO-20261210-12 ← issue#407#1 «Stop tracking jqwik's failure database in git»
- not taken (not a small checkable task): issue#416#1 «B6 comment and DECISIONS still describe rule-generated orders as judged»: not size S; description empty or longer than ~1500 tokens

## 2026-12-11
- not taken (not a small checkable task): issue#422#1 «`Lessons.longest_run` truncates float results with `int()`»: description empty or longer than ~1500 tokens
- accepted: AUTO-20261211-1 ← issue#428#1 «Name the "cargo without an Anchor" rule once in game3d»
- not taken (not a small checkable task): docs/backlog/tech-debt/2026-12-10-LE-320-1.md#1 «Mobile review: a title and a "no mistakes" line for the mistakes card»: kind 'feature' is not bug, debt or proposal
- accepted: AUTO-20261211-2 ← issue#431#1 «Mara's suggested Anchor equals the entry for prices under 50 minor units»
- accepted: AUTO-20261211-3 ← docs/backlog/tech-debt/2026-12-11-LE-206-1.md#1 «Add the ru/en hint texts for Mara's plan goals»
- accepted: AUTO-20261211-4 ← docs/backlog/proposals/2026-12-11-analyst.md#1 «Lesson maths: `longest_run` counts a fractional loss and skips a non-number instead of crashing»
- accepted: AUTO-20261211-5 ← docs/backlog/proposals/2026-12-11-analyst.md#2 «Session review: pin that every mistake except B6/B7 carries the placing time of one of the review's orders»
- accepted: AUTO-20261211-6 ← docs/backlog/proposals/2026-12-11-analyst.md#3 «Game goals: Mara's plan goals have ru/en texts and places that exist (intent 04, invariant 4)»
- accepted: AUTO-20261211-7 ← docs/backlog/proposals/2026-12-11-analyst.md#4 «Mobile review: the mistakes card has a title and says when there were none»
- accepted: AUTO-20261211-8 ← docs/backlog/proposals/2026-12-11-analyst.md#5 «Assistant glossary: no abbreviation in brackets names two different terms»
- accepted: AUTO-20261211-9 ← docs/backlog/proposals/2026-12-11-user.md#1 «Web order form: the price buttons say whose price they are — buyers' (bid) and sellers' (ask)»
- accepted: AUTO-20261211-10 ← docs/backlog/proposals/2026-12-11-user.md#2 «Game: the exchange-refusal goals put the app's word in the brackets — «активные заявки», «свободные деньги»»
- accepted: AUTO-20261211-11 ← docs/backlog/proposals/2026-12-11-user.md#3 «Mobile: «Спросить» and «Помощник» each say what they are for and point to the other; «модель» and «ЦБ» spelled out»
- accepted: AUTO-20261211-12 ← docs/backlog/proposals/2026-12-11-user.md#4 «Web journal: the missing risk points at «Размер позиции» above, not at a «помощник» next to the Assistant panel»
- accepted: AUTO-20261211-13 ← docs/backlog/proposals/2026-12-11-user.md#5 «Amber Cliff: the bond man says what a coupon is, the bookseller's line is not a tautology, the café's «счёт» is the bill»
- accepted: AUTO-20261211-14 ← docs/backlog/proposals/2026-12-11-user.md#6 «Mobile home: the brokerage account says «ценные бумаги», not the slang «бумаги»»
- not taken (not a small checkable task): issue#437#1 «Commit the Godot .uid sidecars for scripts added by the backlog run»: description empty or longer than ~1500 tokens

## 2026-12-12
- accepted: AUTO-20261212-1 ← docs/backlog/tech-debt/2026-12-11-LE-216-1.md#1 «Commit the missing .uid files of lesson_goals»
- accepted: AUTO-20261212-2 ← issue#452#1 «GoalLine: fill a lesson goal's %s with the lesson, not an island»
- not taken (not a small checkable task): issue#455#1 «Make a single-file GUT run exit when a test fails»: path game3d/.gutconfig.json is protected, visual, or build/test/contract configuration; path game3d/README.md is protected, visual, or build/test/contract configuration
- not taken (not a small checkable task): issue#456#1 «IslandGoals.for_refusal returns no `to` key in Spark Harbour»: description empty or longer than ~1500 tokens
- accepted: AUTO-20261212-3 ← issue#460#1 «Commit the missing .uid files of lesson_goals.gd and test_lesson_goals.gd»
- accepted: AUTO-20261212-4 ← docs/backlog/tech-debt/2026-12-12-LE-220-1.md#1 «Keep suggest_stop strictly below the entry for tiny prices»
- accepted: AUTO-20261212-5 ← docs/backlog/proposals/2026-12-12-analyst.md#1 «Game: the refusal after Mara's check no longer says the plan is «approved», and the game3d tools' unit tests run with the data check»
- accepted: AUTO-20261212-6 ← docs/backlog/proposals/2026-12-12-analyst.md#2 «Game3d: every tracked `.gd` has its tracked `.uid`, checked by a test»
- accepted: AUTO-20261212-7 ← docs/backlog/proposals/2026-12-12-analyst.md#3 «Game: a pure helper finds the Anchor that still rests on the exchange, so a new day can keep it»
- accepted: AUTO-20261212-8 ← docs/backlog/proposals/2026-12-12-analyst.md#4 «Game goals: the «What next?» line of every refusal goal on every island is ready to show (harbour shape kept)»
- accepted: AUTO-20261212-9 ← docs/backlog/proposals/2026-12-12-user.md#1 «Glossary: the trailing stop and the trailing take-profit say how they differ»
- accepted: AUTO-20261212-10 ← docs/backlog/proposals/2026-12-12-user.md#2 «Glossary: four new definitions stop leaning on words defined nowhere — breadth, t-statistic, expectancy, edge»
- accepted: AUTO-20261212-11 ← docs/backlog/proposals/2026-12-12-user.md#3 «Mobile session review: the chasing and storm mistakes say what happened in plain words»
- accepted: AUTO-20261212-12 ← docs/backlog/proposals/2026-12-12-user.md#4 «Mobile calendar: «Реальная ставка» says it is the rate minus inflation, in the app and on the web»
- accepted: AUTO-20261212-13 ← docs/backlog/proposals/2026-12-12-user.md#5 «Mobile «Мой план»: the rebalancing button does not speak in the masculine»
- accepted: AUTO-20261212-14 ← docs/backlog/proposals/2026-12-12-user.md#6 «Game: the last free-course goal does not speak in the masculine — «Все острова уже повидал»»
- accepted: AUTO-20261212-15 ← docs/backlog/tech-debt/2026-12-12-LE-225-1.md#1 «Keep a voyage that closed exactly level among the traded voyages»
- accepted: AUTO-20261212-16 ← issue#472#1 «Report a malformed data/talks.json as a data problem instead of crashing check_data.py»

## 2026-12-13
- not taken (not a small checkable task): docs/backlog/tech-debt/2026-12-12-AUTO-20261212-15-1.md#1 «Commit the Godot .uid files that main is missing for game3d scripts and tests»: kind 'chore' is not bug, debt or proposal
- not taken (not a small checkable task): issue#483#1 «Commit the Godot .uid sidecar for test_locale_edges.gd (LE-232)»: description empty or longer than ~1500 tokens
- accepted: AUTO-20261213-1 ← docs/backlog/proposals/2026-12-13-analyst.md#1 «Game (2D): in English the order form reads the price and quantity the way the Ladder writes them»
- accepted: AUTO-20261213-2 ← docs/backlog/proposals/2026-12-13-analyst.md#2 «Docs checks pass again: STATUS.md lists ADRs 0044 and 0045 as Proposed, and the teaching index names a real file»
- accepted: AUTO-20261213-3 ← docs/backlog/proposals/2026-12-13-analyst.md#3 «Game3d: delete the ten translation keys no script uses, and keep the count at zero with a test»
- accepted: AUTO-20261213-4 ← docs/backlog/proposals/2026-12-13-user.md#1 «API: a price or quantity with a fractional part is refused, not cut to a whole number»
- accepted: AUTO-20261213-5 ← docs/backlog/proposals/2026-12-13-user.md#2 «Assistant: «why was I refused?» gets an answer about refusals, not my session summary»
- accepted: AUTO-20261213-6 ← docs/backlog/proposals/2026-12-13-user.md#3 «Glossary: «Стоп-лимит» gets an entry — the game's Anchor is one, and nothing says what it is»
- accepted: AUTO-20261213-7 ← docs/backlog/proposals/2026-12-13-user.md#4 «Game: the «lesson still waits» goal says where the lesson is taught»
- accepted: AUTO-20261213-8 ← docs/backlog/proposals/2026-12-13-user.md#5 «Glossary in English: the spread says whose price is whose, the stop-loss does not say «prints»»
- accepted: AUTO-20261213-9 ← docs/backlog/proposals/2026-12-13-user.md#6 «Short sellers' island: the woman in the red scarf names the recall»
- accepted: AUTO-20261213-10 ← issue#492#1 «Commit the Godot .uid sidecars missing on main for eight game3d scripts»
- not taken (not a small checkable task): issue#494#1 «check_data goal-hint check misses typographic and case variants of instrument names»: description empty or longer than ~1500 tokens
- not taken (not a small checkable task): issue#496#1 «Game (2D): switching language keeps a price the new locale cannot read»: description empty or longer than ~1500 tokens

## 2026-12-14
- accepted: AUTO-20261214-1 ← issue#498#1 «Document (or pin) the step limit of FlowGen with fingerprints on»
- accepted: AUTO-20261214-2 ← issue#505#1 «Dividend tax overflows for large per-holder amounts»
- not taken (not a small checkable task): issue#508#1 «Exchange.fingerprint() omits idempotency keys, account names and trade history»: description empty or longer than ~1500 tokens
- not taken (not a small checkable task): issue#513#1 «Determinism property: queries must not change what later queries return»: description empty or longer than ~1500 tokens
- accepted: AUTO-20261214-3 ← docs/backlog/proposals/2026-12-14-analyst.md#1 «Engine: interest on a large or long savings deposit never throws, and the other deposits still accrue»
- accepted: AUTO-20261214-4 ← docs/backlog/proposals/2026-12-14-analyst.md#2 «Engine: no command throws on edge numbers or missing names, checked by a seeded fuzz test»
- accepted: AUTO-20261214-5 ← docs/backlog/proposals/2026-12-14-analyst.md#3 «DECISIONS.md: a new engine Event needs Aika, because FlowGenTest asks the frozen FlowGen to emit every Event»
- accepted: AUTO-20261214-6 ← docs/backlog/proposals/2026-12-14-user.md#1 «Mobile calendar: a planned coupon is shown as «по условиям», not as «факт»»
- accepted: AUTO-20261214-7 ← docs/backlog/proposals/2026-12-14-user.md#2 «Mobile calendar: «волатильность 100%» says it is 100% of normal»
- accepted: AUTO-20261214-8 ← docs/backlog/proposals/2026-12-14-user.md#3 «Mobile «Спросить»: a text answer does not add «модель не предложила экран»»
- accepted: AUTO-20261214-9 ← docs/backlog/proposals/2026-12-14-user.md#4 «Mobile «Разбор сессии»: the empty screen says how it fills up, and where the trade journal is»
- accepted: AUTO-20261214-10 ← docs/backlog/proposals/2026-12-14-user.md#5 «Game: Mara's plan goals say «запиши в план», so they are not mistaken for setting the Anchor in the hall»
- accepted: AUTO-20261214-11 ← docs/backlog/tech-debt/2026-12-14-LE-110-1.md#1 «Commit the Godot .uid files that make test generates»
- not taken (not a small checkable task): issue#527#1 «Fund fee: NAV × TER × days wraps silently for a large fund or a long gap»: description empty or longer than ~1500 tokens

## 2026-12-15
- accepted: AUTO-20261215-1 ← issue#531#1 «Show a squeezed short's AMBER bad debt in the position view»
- accepted: AUTO-20261215-2 ← docs/backlog/tech-debt/2026-12-14-LE-120-1.md#1 «Give a short's leftover cash to the bank when the stop-out leaves AMBER bad debt»
- not taken (not a small checkable task): issue#551#1 «ChargeFundFee journals a fee with a null fund or a negative NAV/basket value»: description empty or longer than ~1500 tokens
- accepted: AUTO-20261215-3 ← docs/backlog/tech-debt/2026-12-15-LE-129-1.md#1 «Check the receiving account before a ledger transfer or settle moves money»
- accepted: AUTO-20261215-4 ← issue#552#1 «Pin the drain order: prices FIFO, conditionals before positions on the same tick»
- accepted: AUTO-20261215-5 ← docs/backlog/proposals/2026-12-15-analyst.md#1 «Fund fee: a large fund or a long gap gets the exact fee, never a wrapped one»
- accepted: AUTO-20261215-6 ← docs/backlog/proposals/2026-12-15-analyst.md#2 «Engine: a fund fee with no fund, or with a negative NAV or basket value, is refused»
- accepted: AUTO-20261215-7 ← docs/backlog/proposals/2026-12-15-analyst.md#3 «Engine: the fingerprint also covers idempotency keys and account names»
- accepted: AUTO-20261215-8 ← docs/backlog/proposals/2026-12-15-analyst.md#4 «Engine: a query never changes what a later query returns»
- accepted: AUTO-20261215-9 ← docs/backlog/proposals/2026-12-15-user.md#1 «Glossary: «Комиссия сети» gets its own entry, so the miner's lesson is not answered with the exchange fee»
- accepted: AUTO-20261215-10 ← docs/backlog/proposals/2026-12-15-user.md#2 «Goals name the glossary's own term in brackets, and a test keeps them so»
- accepted: AUTO-20261215-11 ← docs/backlog/proposals/2026-12-15-user.md#3 «Glossary: the Amber Cliff and crypto goals' words get entries — compound interest, exchange rate, round-the-clock market»
- accepted: AUTO-20261215-12 ← docs/backlog/proposals/2026-12-15-user.md#4 «Pyramid island: the goal does not call the pyramid «лестница» — that word is the order book»
- accepted: AUTO-20261215-13 ← docs/backlog/proposals/2026-12-15-user.md#5 «Olva's consensus talk says what «выручка» is, and the glossary has it»

## 2026-12-16
- accepted: AUTO-20261216-1 ← docs/backlog/tech-debt/2026-12-15-LE-135-1.md#1 «Commit the Godot .uid files that make test generates for six game3d unit tests»
- accepted: AUTO-20261216-2 ← docs/backlog/tech-debt/2026-12-15-LE-250-1.md#1 «Move the mobile asset-scale table from src/statement.ts to src/assets.ts»
- accepted: AUTO-20261216-3 ← issue#574#1 «Mobile plan screen: one place for the "held" filter»
- not taken (not a small checkable task): issue#575#1 «Mobile: one rule for the P&L tone at zero»: description empty or longer than ~1500 tokens
- accepted: AUTO-20261216-4 ← issue#578#1 «Mobile: one place for the ru/en decimal separator»
- not taken (not a small checkable task): issue#583#1 «Make cloud runs start from origin/main even when the clone's local main is stale»: path scripts/cloud/setup-env.sh is protected, visual, or build/test/contract configuration; path docs/backlog/prompts/*.md is protected, visual, or build/test/contract configuration
- not taken (not a small checkable task): issue#585#1 «Mobile MarketSocket: reconnect timer survives close()»: description empty or longer than ~1500 tokens
- accepted: AUTO-20261216-5 ← docs/backlog/proposals/2026-12-16-analyst.md#1 «Web: the live socket survives React StrictMode's second effect run»
- accepted: AUTO-20261216-6 ← docs/backlog/proposals/2026-12-16-analyst.md#2 «Mobile MarketSocket: a reconnect that is pending when close() runs never opens a socket»
- accepted: AUTO-20261216-7 ← docs/backlog/proposals/2026-12-16-analyst.md#3 «Web MarketSocket: a reconnect that is pending when close() runs never opens a socket»
- accepted: AUTO-20261216-8 ← docs/backlog/proposals/2026-12-16-analyst.md#4 «Ledger differential test: receivers that were never opened, too»
- accepted: AUTO-20261216-9 ← docs/backlog/proposals/2026-12-16-analyst.md#5 «Mobile «Мой план»: say when the targets do not add up to 100%»
- accepted: AUTO-20261216-10 ← docs/backlog/proposals/2026-12-16-analyst.md#6 «Mobile: one `Lang` type»
- accepted: AUTO-20261216-11 ← docs/backlog/proposals/2026-12-16-user.md#1 «Game: one pure function gives the "What next?" line for any island, ready for the HUD»
- accepted: AUTO-20261216-12 ← docs/backlog/proposals/2026-12-16-user.md#2 «Game: «Плыви домой» says what waits at home, not «провизия, план, первая заявка или разбор дня»»
- accepted: AUTO-20261216-13 ← docs/backlog/proposals/2026-12-16-user.md#3 «Web order form: an old refusal disappears as soon as I change the order»
- accepted: AUTO-20261216-14 ← docs/backlog/proposals/2026-12-16-user.md#4 «Web order book: the two halves say who is selling and who is buying»
- accepted: AUTO-20261216-15 ← docs/backlog/proposals/2026-12-16-user.md#5 «Web trades tape: ▲ and ▼ are explained once, under the title»
- accepted: AUTO-20261216-16 ← docs/backlog/proposals/2026-12-16-user.md#6 «Web session review: the summary says what «результат» counts and uses «средний R», like the mobile app»
- not taken (not a small checkable task): issue#595#1 «Web account nudges: drop the subscription made after the effect's cleanup»: description empty or longer than ~1500 tokens
- not taken (not a small checkable task): docs/backlog/tech-debt/2026-12-16-AUTO-20261216-6-1.md#1 «Make the merge gate's skip scan ignore method calls named pending()»: path scripts/backlog/backlog.py is protected, visual, or build/test/contract configuration; path scripts/backlog/test_backlog.py is protected, visual, or build/test/contract configuration
- not taken (not a small checkable task): issue#596#1 «Web OrderForm: a component test pins that edits clear the submit message»: description empty or longer than ~1500 tokens

## 2026-12-17
- accepted: AUTO-20261217-1 ← issue#600#1 «Web order form: ignore a submit result that lands after the order was edited»
- accepted: AUTO-20261217-2 ← docs/backlog/tech-debt/2026-12-16-LE-264-1.md#1 «Mobile «Спросить»: show the question's error through useErrorText»
- accepted: AUTO-20261217-3 ← docs/backlog/tech-debt/2026-12-16-LE-273-1.md#1 «Let the web stop form send a zero offset»
