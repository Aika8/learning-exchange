# 0040. Cut a torn last journal line aside on start; fail loudly on damage anywhere else

- Status: Accepted
- Date: 2026-12-02
- Pattern(s): Append-only log with tail recovery (write-ahead-log style), Adapter (the rule lives in the journal adapter)

## Context
ADR-0005 makes the JSON-lines journal the source of truth: the exchange is rebuilt on start by replaying it. The file
adapter (`backend/app/src/main/java/app/journal/FileJournal.java`) writes one event per line and flushes per batch.
A crash, a kill -9 or a full disk in the middle of a write can leave the **last** line half-written. Today:

- `readAll` parses every line and throws on the first one it cannot read, so the exchange does not start at all;
- `append` opens the file in `APPEND` mode, so if someone "fixes" the start by hand without cutting the line, the next
  event is glued onto the broken one and the damage moves into the middle of the file, where it is permanent.

A torn tail is the one kind of damage that a crash produces by itself and that has an obvious, safe repair: the
event on that line was never fully written, so nobody can have seen it confirmed. Damage anywhere else (a line in the
middle, a line from a newer format) is not a crash artefact; it means the file was edited or the build is wrong.

## Decision
On start, before the replay, `FileJournal` checks the end of the file (implemented by LE-398):

1. **Torn tail.** If the last non-blank line is not well-formed JSON, the bytes from the start of that line to the end
   of the file are moved to a sibling file `journal.jsonl.torn-<UTC yyyyMMdd'T'HHmmss'Z'>` (the name of the journal
   file plus the suffix), the journal is truncated back to the end of the previous line (just after its `\n`), and a
   warning is logged with the file name, the line number and the number of bytes moved. Then the replay runs on the
   whole lines as usual. The moved bytes are kept, never deleted, so a person can look at them.
2. **Missing newline only.** If the last line is well-formed and readable but the file does not end with `\n`, the
   event is kept and a `\n` is written before the next append, so the next event starts on its own line.
3. **Everything else still fails loudly**, as today, with the line number in the message:
   - an unreadable line that is not the last non-blank line;
   - a last line that is well-formed JSON but cannot be mapped to an event (unknown `type`, a newer `v`, a missing
     field) — that is a version or build problem, not a torn write, and cutting it would silently lose a real event.

"Torn" means exactly "the JSON parser cannot read this line as one complete JSON value". At most one line is ever
cut, only once per start, and only the last one. Nothing in the engine or in `ExchangeService` changes: the rule
lives in the adapter, behind the `Journal` port, because only the file adapter can tear a line.
The in-memory journal is unaffected.

## Why this and not the alternatives
| Alternative | Why not (now) |
|---|---|
| (a) Keep failing on start and tell the person to cut the line by hand | Correct but hostile: a crash during a bot run means a dead exchange until someone edits a 30 MB file; and a careless edit is how the gluing bug happens |
| (b) **Cut only a torn last line aside, fail on anything else** (chosen) | The one repair that is safe by construction: a half-written line was never confirmed to anyone |
| (c) Skip every unreadable line wherever it is | Hides real corruption and lost events in the middle of history; replay could then diverge far from the cause |
| (d) Per-line checksums or length prefixes | A new line format (an ADR-0020 version bump and upcaster) for a learning journal; the JSON parser already tells a whole line from a torn one |
| (e) Write to a temp file and rename per batch | Rewrites the whole file per batch; does not fit an append-only log of tens of MB |

## Pros
- A crash in the middle of a write costs at most the one event that was being written, and the exchange starts again.
- The cut bytes are kept beside the journal, so nothing is destroyed and the warning says where to look.
- The next append always starts on a fresh line, so damage cannot spread into the middle of the file.
- Real corruption and version mismatches are still loud, so the audit trail of ADR-0005 stays trustworthy.

## Risks and costs
- **A torn consequence still stops the start.** A batch is one decision and its consequences (`OrderAccepted` then
  `TradeExecuted` …). If the torn line was a consequence, cutting it leaves a batch that ends early and
  `Exchange.replay` fails with "journal ends before …". That is the replay's own check and stays as it is; the warning
  about the torn file is logged first, so the person sees both. Making batches atomic in the file (a batch marker or
  cutting back to the last whole batch) would be a separate decision.
- Could a cut line still read as well-formed JSON? Every journal line is one JSON object, and an object is closed
  only by its final `}`, so a line cut anywhere before its end never parses. If a line ever did parse and still
  could not be mapped to an event, rule 3 fails loudly instead of guessing.
- The start now writes to the journal directory (truncate + a new file). If the directory is read-only, the start
  fails with the I/O error — the same as today's failing start, just with a clearer message.
- How we notice: the warning in the log and a `journal.jsonl.torn-*` file next to the journal. `make reset` deletes
  only `journal.jsonl`; torn files stay until removed by hand.

## How to explain it (teaching note)
"An append-only log can only be damaged at its end by a crash, so on start we check the last line: if it is a
half-written write, we move it aside and carry on; anything else wrong is a real problem and we refuse to start.
It's the same idea as a database's write-ahead log recovery — trust the whole records, drop the torn tail, never guess
in the middle."
