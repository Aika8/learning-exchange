# E2E in a cloud session (LE-039)

Run on 2026-11-29 in a cloud session (Linux, JDK 25, Node 24, Playwright 1.65.1).

## How to run

```bash
(make dev PORT=8091 JOURNAL=memory >/tmp/dev.log 2>&1 &)
for i in $(seq 90); do curl -fs localhost:8091/api/v1/instruments >/dev/null && break; sleep 2; done
cd clients/web && npm ci && E2E_API_URL=http://localhost:8091 npx playwright test; cd ../..
make stop PORT=8091      # then `make ps` shows nothing
```

- `E2E_API_URL` picks the backend; `playwright.config.ts` passes it to the Vite dev server as `VITE_API_URL`.
  Without it nothing changes: the web client's default `http://localhost:8080` (`make e2e` as before).
- `CHROME_PATH` (the cloud sets it to `/usr/bin/google-chrome`, Chrome for Testing 158) becomes the browser's
  `executablePath`, so `playwright install` is not needed. Without it Playwright uses its own browser.

## Time taken

| Step | Time |
|---|---|
| backend up on 8091 (`make dev`, first Gradle build in the session) | ~46 s |
| `npm ci` in `clients/web` | ~3 s |
| `npx playwright test` (Vite start + 1 test) | ~5 s (test itself 1.6–1.8 s) |

## What failed

Nothing: `skeleton.spec.ts` passed twice, port 8091 was free afterwards.

## Caveat

The web server stays on port 5173 with `reuseExistingServer: true`: if a Vite dev server is already running on 5173
(started without `VITE_API_URL`), Playwright reuses it and the tests talk to that server's backend, not
`E2E_API_URL`. In a fresh cloud session nothing runs on 5173.
