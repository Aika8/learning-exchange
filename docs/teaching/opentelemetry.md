# OpenTelemetry — open the trace of one order

Why it is built this way: [ADR-0043](../adr/0043-opentelemetry-traces-and-metrics.md). This page is the hands-on part.

## 1. Start the stack and the exchange (5 minutes)

```bash
make otel-up            # one container: OTLP collector + Tempo + Prometheus + Loki + Grafana (needs Docker)
make dev OTEL=1         # the exchange with the `otel` profile: traces and metrics go to localhost:4318
```

Without `OTEL=1` nothing is exported and nothing complains; the metrics are still at
http://localhost:8080/actuator/metrics (e.g. `/actuator/metrics/exchange.orders`). `make otel-down` stops the stack.

Place an order in any client (or with `curl`), then open Grafana: http://localhost:3000 → **Explore** → data source
**Tempo** → **Search**, or TraceQL:

```
{ name = "exchange.place" && span.exchange.instrument = "SILK-SPARK" }
```

Click a trace. You see this (a market BUY of 2 SILK that filled against a bot's quote):

![One order as one trace](opentelemetry/1-order-trace.jpg)

## 2. What each span means

| Span | Thread | What it tells you | Code |
|---|---|---|---|
| `http post /api/v1/orders` | Tomcat | The request as the client saw it: route, status, total time. Made by Spring, not by us. | Spring MVC observation |
| `sequencer.queue` (first) | → sequencer | The auth check: looking up the token's account also goes through the single writer. | `Sequencer.submit` → `OtelTelemetry.carry` |
| `exchange.place` | Tomcat | The use case: "place an order". Instrument, side, type; `exchange.rejection` if refused. | `ExchangeService.place` |
| `sequencer.queue` | → sequencer | How long the command **waited** for the single writer (ADR-0006). Grows when bots are busy. | `OtelTelemetry.carry` |
| `engine.execute` | sequencer | The pure engine matching the order: accepted or not, order id, how many trades, how many events. | `ExchangeService.execute` → `OtelTelemetry.engine` |
| `journal.append` | sequencer | Writing the events to the journal — after the engine decided, as event sourcing requires. | `TracingJournal` |
| `market-data.broadcast` | market-data | A separate trace: the 100 ms tick that sent these events (and others) to WebSocket clients. It **links** back to `exchange.place`. | `MarketDataHub.tick` |

Click `engine.execute` to see its attributes — market facts only:

![The engine call's attributes](opentelemetry/2-engine-span.jpg)

Three things worth noticing:

1. **The thread hop.** `exchange.place` runs on a Tomcat thread, `engine.execute` on `sequencer-exchange`. The
   current span lives in a thread-local `Context`; it reaches the other thread only because `OtelTelemetry.carry`
   captures it before the hand-over and makes it current again after. Comment that line out and the engine spans
   vanish from the order's trace (try it: `BotDecisionTraceTest` and `OrderTraceTest` fail).
2. **Siblings, not nesting.** `journal.append` is not inside `engine.execute`: the engine only computes, the
   application service then journals and notifies (`ExchangeService.run`). The trace draws the architecture.
3. **A link, not a parent.** One broadcast carries events of many orders, a span has one parent — so the broadcast
   is its own trace with links. In Grafana: the broadcast span → *References*.

A **bot decision**: search `{ name = "bot.tick" }` — `bot.tick` → `bot.step` (one per bot, `bot.name`) →
`exchange.place` → the same spans as yours. Bots use the port exactly like a person (ADR-0007). Only every 10th tick
is traced (`exchange.telemetry.bot-tick-every`), so your order is not buried.

**Claude calls** (assistant, generative UI): a `claude.messages` span under the request that asked, with model and
token counts — never the prompt or the answer.

## 3. Metrics next to the trace

Explore → **Prometheus** (names get `_total` / `_milliseconds_…` suffixes from OTLP):

| Question | PromQL |
|---|---|
| Orders per second, by outcome | `sum by (outcome) (rate(exchange_orders_total[1m]))` |
| Match latency, p99 | `histogram_quantile(0.99, sum by (le) (rate(exchange_engine_execute_milliseconds_bucket{command="PlaceOrder"}[5m])))` |
| Waiting for the single writer | `exchange_sequencer_wait_max_milliseconds` |
| Journal append latency | `exchange_journal_append_max_milliseconds` |
| WebSocket clients | `exchange_ws_clients` |
| Claude tokens spent | `sum by (feature, type) (increase(claude_tokens_total[1h]))` |

## 4. How this compares to work

At work the admins attach the **OpenTelemetry Java agent** (a `-javaagent` flag in the deployment): it rewrites
bytecode at start-up and gives HTTP, JDBC, Kafka and HTTP-client spans with no code. Here we use Spring Boot's own
starter instead, so the wiring is visible: Boot builds the SDK (`OpenTelemetry` bean, sampler, OTLP exporter when an
endpoint is set), Spring MVC makes the HTTP span, and our adapter in `app/telemetry/` makes the domain spans. The
agent never knows your domain: `exchange.place`, the queue wait and the engine call are always somebody's code.

Where things are configured: `application.properties` (export off, actuator), `application-otel.properties`
(endpoints, 100% sampling), `app/telemetry/TelemetryConfig.java` (beans), `app/telemetry/SpanAttributes.java` (what
may go into a span — the personal-data allow-list).

## 5. Five-minute exercises

1. Predict: if 10 bots are busy, which span grows — `engine.execute` or `sequencer.queue`? Check with a trace while
   the clock runs ×60.
2. Place an order that is refused (too big). Is the trace red? Why should a refusal not be an error
   (`OrderTraceTest.aRejectedOrderIsAnAnswerNotAnError`)?
3. Add `exchange.qty` to the `PlaceOrder` attributes in `SpanAttributes`. Is the quantity personal data? Is it a good
   *metric* tag? (Hint: cardinality.)
4. Why does `ArchitectureTest.coreKnowsNoObservabilityLibrary` forbid `io.opentelemetry` in `application` too, not
   only in the engine?
