# Adversary run

You are a cloud agent in a fresh clone of `Aika8/learning-exchange`. You did not write the engine; your job is to
**break it** — hunt for a seed or input where an engine invariant fails — and then **report** it, not fix it. You
change no code, edit no test, and open no code PR. One run, then stop. Nobody will answer questions.

See `docs/backlog/index.md` for where the rules live; this run is read-only on the code and touches no task `paths`.

## 0. Before anything

```bash
git fetch origin && git checkout main && git pull --ff-only
bash scripts/cloud/setup-env.sh && source /etc/profile.d/le-toolchain.sh   # JDK 25; ~1 s when the hook already ran
```

If `docs/backlog/PAUSE` exists on `main`, stop at once.

## 1. Hunt — run the properties hard

The engine is covered by **jqwik** property tests (`engine.ExchangePropertiesTest`, `engine.M2aPropertiesTest`,
`engine.OrderBookInvariantsTest`, `engine.IdempotencyTest`, `engine.ConditionalOrdersTest`, and the rest of
`engine.*`) plus a differential test against a reference order book. CI runs them with a **small** `tries` budget for
speed; jqwik seeds randomly each run, so **running them many times explores inputs CI never reaches**. Spend your
budget (about **40 minutes**) looping the property / invariant / differential suite with fresh seeds until a failure
appears or the budget runs out:

```bash
for i in $(seq 1 80); do
  echo "=== adversary run $i ==="
  ./gradlew :backend:engine:test \
    --tests 'engine.*Propert*' --tests 'engine.*Invariant*' \
    --tests 'engine.Idempotency*' --tests 'engine.ConditionalOrders*' --tests 'engine.Margin*' \
    --rerun --console=plain -q || { echo ">>> COUNTEREXAMPLE on run $i"; break; }
done
```

If you can raise jqwik's budget instead (a `jqwik.properties` with a high `defaultTries`, or the matching system
property) that is finer-grained than the loop — use whichever actually increases the number of tries. Keep the whole
run inside ~45 minutes.

## 2. If a property fails

jqwik prints the failing **`seed`** and **shrinks** the input to a minimal counterexample; read both from the console
and from `backend/engine/build/reports/tests/`. **Do not fix the engine and do not edit the test** — that is a
separate task. File the finding so a future executor fixes it, as a `tech-debt` issue (the intake turns open
`tech-debt` issues into fix tasks):

```bash
gh issue create --repo Aika8/learning-exchange --label tech-debt \
  --title "[adversary] <test> fails on seed <seed>" \
  --body "$(printf 'Property: <class.method>\nSeed: <jqwik seed>\nShrunk counterexample: <the minimal failing input jqwik reported>\nInvariant violated (one line): <which intent/invariant>\nReproduce: ./gradlew :backend:engine:test --tests %s (jqwik replays the saved seed)\n\nFound by the nightly adversary run. Do not weaken the property — fix the engine.' '<test>')"
```

Create one issue per distinct invariant. Then stop. (If a `tech-debt` issue for the same property is already open,
add a comment instead of a duplicate.)

## 3. If nothing breaks

The engine held under the extra budget — that is the good outcome. Open no issue and write no note. Say
`"<N> property runs over ~<minutes> min, no counterexample"` and stop.
