# 0043. Trace one order end to end with OpenTelemetry; metrics through Micrometer; the core stays observability-free

- Status: Accepted
- Date: 2026-12-09
- Pattern(s): Port & Adapter (a `Telemetry` port), Decorator (journal, Claude gateway), Context propagation across a
  thread hop, Span links for a batch

## Context

At work the admins attached OpenTelemetry to Aika's services: she opens a trace in Grafana and sees spans, but the
wiring is invisible to her. Here she should see *how* it is wired, on one order: the HTTP request → the application
service → the engine call → the journal append → the WebSocket market-data broadcast, and one bot decision, with
metrics next to the trace.

Forces in this codebase:

- **The engine is framework-free and deterministic** (CLAUDE.md, ArchUnit in `backend/app/src/test/java/app/`):
  no imports outside the JDK, no clock, no I/O. `application` and `bots` are plain Java too (`coreKnowsNoAdapters`).
- **One writer** (ADR-0006, ADR-0018): every command runs on the `sequencer-exchange` thread. An HTTP request thread
  hands the command over and waits. OpenTelemetry keeps "the current span" in a thread-local `Context`, so the trace
  breaks at that hop unless someone carries the context across.
- **The WebSocket broadcast is batched**: `MarketDataHub` only enqueues events on the sequencer thread; a 100 ms
  ticker sends whatever piled up, from several orders at once. One broadcast has many causes.
- **Nothing must be required to run**: `make dev`, CI and the cloud backlog run have no collector. No crash, no
  "connection refused" every minute.
- Spring Boot is **4.1.2** (`backend/app/build.gradle`). Boot 4 ships `spring-boot-starter-opentelemetry`: the
  OpenTelemetry SDK, Micrometer Tracing bridged to it, OTLP exporters for traces and (through Micrometer) metrics.
  Checked against the current Spring Boot reference (Observability, Tracing, Metrics) on 2026-12-09: trace export is
  configured only when `management.opentelemetry.tracing.export.otlp.endpoint` is set; OTLP metrics export is on by
  default (to `localhost:4318`); default sampling is `parent-based-trace-id-ratio` at 0.1.

## Decision

1. **Spring Boot's OpenTelemetry starter, not the Java agent.** `backend/app` depends on
   `spring-boot-starter-opentelemetry` and `spring-boot-starter-actuator`. Spring MVC's own observation gives the
   root span of each HTTP request (`http post /api/orders`). Our own spans use the **OpenTelemetry API**
   (`io.opentelemetry.api.trace.Tracer`) from the `OpenTelemetry` bean Boot builds; Micrometer Tracing's OTel bridge
   keeps its current span in the same OTel `Context`, so our spans nest under the HTTP span. Metrics use
   **Micrometer** (`MeterRegistry`), exported over OTLP by `micrometer-registry-otlp` when switched on.

2. **A `Telemetry` port in `application`, an OpenTelemetry adapter in `app`.** `application.Telemetry` is a plain
   Java interface with a no-op `Telemetry.NONE` (the default everywhere: tests, REPL, bots without Spring):
   - `carry(work)` — captures the caller's context; the `Sequencer` wraps every submitted command with it, so the
     command continues the caller's trace on the sequencer thread (and the adapter times the queue wait);
   - `engine(command, execute)` — wraps every `Exchange.execute` call in `ExchangeService` (one private method);
   - `span(name, attributes, body)` — a named child span for the application's own steps (`exchange.place`,
     `exchange.cancel`, `bot.step`).
   `app.telemetry.OtelTelemetry` implements it. The **engine is untouched**: it never knows it is observed, its
   ArchUnit rule already forbids anything outside `java.lang`/`java.util`, and a new rule makes it explicit:
   no class in `engine`, `application` or `bots` depends on `io.opentelemetry..` or `io.micrometer..`.

3. **Spans of one order** (names are `<area>.<verb>`, lower case; attributes use our own `exchange.*` / `bot.*` /
   `claude.*` namespaces, plus OTel semantic names where one exists):

   ```
   http post /api/v1/orders            Tomcat thread      Spring MVC observation (scope org.springframework.boot)
   ├─ sequencer.queue                  (auth: the token's account is looked up on the single writer too)
   └─ exchange.place                   Tomcat thread      ExchangeService via the port
      ├─ sequencer.queue               waiting for the single writer (start = handed over, end = picked up)
      ├─ engine.execute                sequencer thread   OtelTelemetry.engine around Exchange.execute
      └─ journal.append                sequencer thread   TracingJournal decorator
   market-data.broadcast               market-data ticker, its own trace, links → exchange.place
   ```

   | Span | Attributes |
   |---|---|
   | `exchange.place` / `exchange.cancel` | `exchange.instrument`, `exchange.side`, `exchange.order_type` / `exchange.order_id`; `exchange.rejection` if refused |
   | `engine.execute` | `exchange.command`, instrument, side, order type, `exchange.accepted`, `exchange.rejection`, `exchange.order_id`, `exchange.trades`, `exchange.events` |
   | `journal.append` | `exchange.events` |
   | `market-data.broadcast` | `exchange.events`, `ws.clients`; one link per traced span whose events it sends |

   The engine decides, then the application service journals and notifies: so `journal.append` is a *sibling* after
   `engine.execute`, both under `exchange.place`, exactly as `ExchangeService.run` does it. A refusal
   (`INSUFFICIENT_FUNDS`…) is an answer, not a failure: it is an attribute and the span status stays unset.

   A bot decision: `bot.tick` (root, bots thread) → `bot.step` (`bot.name`, `exchange.instrument`) →
   `exchange.place` → the same `engine.execute` and `journal.append` — a bot uses the port like a person.

4. **Never personal data in attributes.** No account id (it is built from the login name: `acc-<name>`), no
   login name, no idempotency key, no order note (why / mood), no token, no prompt or answer text. The only place
   that turns a `Command` into attributes is `app.telemetry.SpanAttributes`, an allow-list per command type; a test
   places an order as a recognisable person with a note and asserts none of it appears in any span. Bot names are
   configuration (`bots.yaml`), not people, and are allowed.

5. **Only HTTP requests and bot ticks start traces.** `engine.execute`, `journal.append` and `bot.step` are made only
   inside an existing sampled trace; the economy and interest timers run commands without one, so they add metrics
   but not a trace a second. A bot tick is traced every `exchange.telemetry.bot-tick-every` ticks (default 10, i.e.
   one trace every 5 s at `tickMillis: 500`), so the bots do not bury the one order Aika is looking for. HTTP
   requests are sampled at 100% in the `otel` profile (one user, local); production would keep Boot's 10% or less.

6. **The WebSocket broadcast is linked, not parented.** A broadcast carries events from many orders; a span has one
   parent. So `market-data.broadcast` is a root span with a span *link* to each span that published its events
   (`exchange.place`, or `bot.step`'s place). A tick that carries nothing traced makes no span. In Grafana/Tempo or Jaeger the order's trace shows the link and one click opens the broadcast.

7. **Metrics** (Micrometer names; OTLP turns dots into the backend's convention):

   | Metric | Type | Tags | Answers |
   |---|---|---|---|
   | `exchange.orders` | counter | `instrument`, `side`, `outcome` (`accepted`/rejection code) | orders per second |
   | `exchange.engine.execute` | timer | `command` | how long one match takes |
   | `exchange.sequencer.wait` | timer | — | how long a command waits for the single writer |
   | `exchange.journal.append` | timer | — | journal append latency |
   | `exchange.ws.clients` | gauge | — | connected WebSocket clients |
   | `claude.calls` | timer | `feature` (`assistant`/`genui`), `outcome` | Claude latency and errors |
   | `claude.tokens` | counter | `feature`, `type` (`input`/`output`) | tokens spent |
   | `http.server.requests` | timer | Boot's | the REST side, for free |

   `claude.messages` is also a span (with `gen_ai.request.model`, token counts, status — never the prompt), under
   the HTTP request that asked for advice or a screen.

8. **Off by default, opt-in to see it.** `application.properties` switches OTLP metrics export off; no trace
   endpoint is set, so no span exporter exists. `/actuator/metrics` is exposed on the dev server, so the metrics can
   be read without any collector. The `otel` Spring profile (`application-otel.properties`) sets the OTLP endpoints
   to `localhost:4318`, turns metrics export on and samples 100%. `make otel-up` starts one all-in-one container
   (Grafana LGTM: collector + Tempo + Prometheus/Mimir + Grafana) and `make dev OTEL=1` starts the exchange with the
   profile. Without the container nothing changes.

## Why this and not the alternatives

| Alternative | Why not (now) |
|---|---|
| OpenTelemetry **Java agent** (`-javaagent:opentelemetry-javaagent.jar`, what admins usually attach) | Zero code, which is exactly what hides the wiring Aika wants to learn. It instruments libraries (Tomcat, JDBC, HTTP clients) but knows nothing of our sequencer, engine or journal — we would still write the same manual spans, and the agent would also need to carry context across our own executor. A jar to download and keep updated, bytecode rewriting in tests. The teaching doc explains what the agent would do at work. |
| OTel's own **Spring Boot starter** (`opentelemetry-spring-boot-starter`) | Community-supported; Spring documents its own Micrometer + OTLP path as the supported one for Boot 4. Two competing auto-configurations would be confusing. |
| Micrometer **Observation API** for our spans too | One API for spans and metrics, but it hides OpenTelemetry behind another abstraction; the point here is to read OTel's `Span`, `Context`, `Tracer`, links. Metrics stay Micrometer because Boot exports OTel SDK metrics only through Micrometer. |
| Spans **inside the engine** (around matching, per trade) | Breaks the engine's purity rule and its determinism tests' premise. The engine call is one span from outside; its result (trades, events) becomes attributes. |
| Parent the broadcast to the first order of the batch | Wrong for every other order in the batch; links are what OTel provides for fan-in. |
| Trace every bot tick | ~2 traces a second of bot noise; the order she placed is hard to find. |
| Export to `localhost:4318` always | Every `make dev`, CI run and cloud run would log export failures. |

## Pros

- One click from an HTTP request to the exact engine call, its trades and the journal write, across the single-writer
  thread hop — the wait for the writer is its own `sequencer.queue` span (and the `exchange.sequencer.wait` metric).
- The core keeps its rules: the engine never imports OTel, `application`/`bots` only know a five-line port.
- The personal-data rule lives in one allow-list with a test.

## Risks and costs

- **Overhead on the single writer**: every command now starts/ends a span and records two timers on the sequencer
  thread. With no trace in progress the span calls are no-ops; timers cost ~100 ns. Noticed by
  `exchange.engine.execute` itself and the existing performance tests.
- **High-cardinality tags**: `instrument` arrives as a client's string before the engine checks it, so
  `SpanAttributes.instrument` lets only catalogue ids through and turns anything else into `other` (for metric tags
  and span attributes alike); order ids are span attributes only, never metric tags.
- **Exception messages**: engine invariant messages name accounts (`unknown account: acc-…`), so a failure is
  recorded by its exception type and status only (`SpanAttributes.failed`), never `recordException`.
- **Boot 4 auto-configuration changes** (property names moved between 3.x and 4.0). Covered by the span-structure
  test, which runs the real auto-configuration.
- **A new Docker image** (`grafana/otel-lgtm`) for the opt-in stack; pulled only on `make otel-up`.

## How to explain it (teaching note)

"A trace is a tree of spans that share a trace id; the current span lives in a thread-local context. Our exchange
has a single-writer thread, so the context has to be carried across explicitly — that is what `Telemetry.carry`
does in the Sequencer. The core only knows a port; the OpenTelemetry adapter decides span names and which attributes
are safe. A batched WebSocket broadcast has many causes, so it links to them instead of pretending to have one
parent. At work the agent does the library part for you; the domain spans are always somebody's code."

Walkthrough with screenshots: [docs/teaching/opentelemetry.md](../teaching/opentelemetry.md).
