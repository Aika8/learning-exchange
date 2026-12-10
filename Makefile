.PHONY: otel-up otel-down ps stop playtest test test-backlog test-backend test-web test-mobile check-game3d-data test-game test-game3d game game3d assets dev reset repl web mobile mobile-web gen-api e2e clean comic-panels sheet-check look-golden look-golden-update look-known render-cloud

# Run every test in the repo: backend (Gradle), both clients (unit tests, i18n keys, type check) and the game.
# Works in a clean clone: client dependencies are installed with `npm ci` first. Without Godot the game tests are
# skipped with a note (CI has no Godot). E2E is separate: `make e2e`.
test: test-backlog test-backend test-web test-mobile check-game3d-data test-game test-game3d

test-backend:
	./gradlew test

# The cloud backlog run (docs/backlog/README.md): its rules as code, and the queue's format.
test-backlog:
	python3 -m unittest discover -s scripts/backlog -p 'test_*.py'
	python3 scripts/backlog/backlog.py lint

# `npm ci` runs when node_modules is missing or older than package-lock.json (always in a clean clone).
clients/%/node_modules/.ci-stamp: clients/%/package-lock.json
	cd clients/$* && npm ci
	touch $@

test-web: clients/web/node_modules/.ci-stamp
	cd clients/web && npm test

test-mobile: clients/mobile/node_modules/.ci-stamp
	cd clients/mobile && npm test

# Game: GUT unit tests headless (needs Godot 4 on PATH: `brew install --cask godot`).
test-game:
	@if command -v godot >/dev/null 2>&1; then \
		cd game && godot --headless --path . --import >/dev/null 2>&1; godot --headless --path . -s addons/gut/gut_cmdln.gd; \
	else \
		echo "test-game: skipped, godot is not on PATH (brew install --cask godot)"; \
	fi

# 3D game client (ADR-0017): GUT unit tests headless.
# The game's data files are in the repository and whole. No Godot needed, so CI runs it.
check-game3d-data:
	python3 game3d/tools/check_data.py

test-game3d:
	@if command -v godot >/dev/null 2>&1; then \
		cd game3d && godot --headless --path . --import >/dev/null 2>&1; godot --headless --path . -s addons/gut/gut_cmdln.gd; \
	else \
		echo "test-game3d: skipped, godot is not on PATH"; \
	fi

# The scripted playtest (game3d/scripts/playtest.gd): a bot plays one game day and each refusal of the day loop
# against its own exchange on 8091 (JOURNAL=memory), started and stopped by the script. Logs, steps.json and a
# screenshot per step: build/playtest/<scenario>/. HEADLESS=1: no window, no screenshots (CI). SCENARIO=day|refusals.
playtest:
	HEADLESS=$(HEADLESS) SCENARIO=$(SCENARIO) game3d/tools/playtest.sh

# Download the CC0 art of game3d (ADR-0019): game3d/assets.lock → game3d/assets/ (git-ignored), MD5-checked.
assets:
	game3d/tools/fetch_assets.sh

# Render every comic panel in the engine (ADR-0045) into game3d/art/comic (+ tails.json). Needs `make assets` and a
# visible, uncovered window for a few minutes; ONLY=<talk>[,<talk>…] for some talks.
comic-panels:
	cd game3d && godot --headless --path . --import >/dev/null 2>&1; godot --path . --resolution 1920x1080 --always-on-top -- --comic=res://art/comic $(if $(ONLY),--only=$(ONLY),)

# Look checks of game3d against Aika's concept sheets (docs/design/look-check.md).
# sheet-check: the sheet next to the game's render, labelled, colours under it → $(OUT)/<role or island>.png.
#   make sheet-check ROLE=captain | ISLAND=crypto [OUT=/tmp/le-look]
# look-golden: one key view per island against game3d/tests/golden/ with a tolerance; fails when one changed.
# Both render: they open a 1280x720 window for about a minute and close it themselves. Keep it uncovered (a covered
# window on macOS is not drawn: the run warns that its pictures are stale), so they do not run in CI. look-known and
# the tests need no window.
# render-cloud: the render flags on Linux without a GPU or a screen (cloud sessions): Xvfb + Mesa lavapipe, packages
# from scripts/cloud/setup-env.sh. Pictures for layout, never compared with the Mac goldens (game3d/README.md).
#   make render-cloud ARGS="--views=/tmp/v --only=harbour"   |   ARGS="make sheet-check ROLE=captain"
render-cloud:
	game3d/tools/render_cloud.sh $(ARGS)

OUT ?= /tmp/le-look
sheet-check:
	@if [ -z "$(ROLE)$(ISLAND)" ]; then echo "usage: make sheet-check ROLE=<role> | ISLAND=<island> [OUT=dir]  (roles and islands: game3d/data/look/sheets.json)"; exit 2; fi
	cd game3d && godot --headless --path . --import >/dev/null 2>&1; godot --path . --resolution 1280x720 -- --sheet-check=$(abspath $(OUT)) $(if $(ROLE),--role=$(ROLE),) $(if $(ISLAND),--island=$(ISLAND),)

look-golden:
	cd game3d && godot --headless --path . --import >/dev/null 2>&1; godot --path . --resolution 1280x720 -- --golden=$(abspath $(OUT))/golden $(if $(ONLY),--only=$(ONLY),)

# Only after a look change that Aika approved: the new key views become the golden ones.
look-golden-update:
	cd game3d && godot --headless --path . --import >/dev/null 2>&1; godot --path . --resolution 1280x720 -- --golden=$(abspath $(OUT))/golden --golden-update $(if $(ONLY),--only=$(ONLY),)

# What the machine checks flag now, in game3d/data/look/known.json's shape (to compare, not to overwrite unasked).
look-known:
	cd game3d && godot --headless --path . --import >/dev/null 2>&1; godot --headless --path . -- --look-known=$(abspath $(OUT))/known.json

# Start the 3D game «Летопись Ветров» (run `make dev` and `make assets` first).
game3d:
	cd game3d && godot --headless --path . --import >/dev/null 2>&1; godot --path .

# Start the game «Летопись Ветров» (run `make dev` first).
game:
	cd game && godot --headless --path . --import >/dev/null 2>&1; godot --path .

# Start the exchange with its bots: REST + WebSocket on http://localhost:8080 (journal in data/journal.jsonl).
# Another port: `make dev PORT=8091` (agent sessions: always another port, journal in memory: JOURNAL=memory).
# Refuses to start when the port is taken. Stop it with Ctrl+C or `make stop`.
PORT ?= 8080
JOURNAL ?= data/journal.jsonl
# OTEL=1 adds the `otel` profile: traces and metrics go to a collector on localhost:4318 (`make otel-up`, ADR-0043).
OTEL ?=
dev:
	@scripts/exchange-procs.sh check $(PORT)
	./gradlew --console=plain :backend:app:bootRun --args='--server.port=$(PORT) --exchange.journal=$(JOURNAL)$(if $(OTEL), --spring.profiles.active=otel,)'

# Local OpenTelemetry stack (ADR-0043): one all-in-one container — OTLP collector, Tempo (traces), Prometheus
# (metrics), Loki, Grafana on http://localhost:3000 (no login). Opt-in: nothing else needs it. Needs Docker.
OTEL_IMAGE ?= grafana/otel-lgtm:0.41.2
otel-up:
	docker run -d --rm --name learning-exchange-otel -p 3000:3000 -p 4317:4317 -p 4318:4318 $(OTEL_IMAGE)
	@echo "Grafana: http://localhost:3000  — then: make dev OTEL=1 (or PORT=8091 JOURNAL=memory OTEL=1)"

otel-down:
	docker stop learning-exchange-otel

# Exchange servers and Gradle test workers of every checkout/worktree of this repo: pid, port, age, CPU, folder.
ps:
	@scripts/exchange-procs.sh ps

# Stop the exchange started from this folder (`make stop PORT=8091` stops the one on that port instead).
stop:
	@scripts/exchange-procs.sh stop $(if $(filter command line,$(origin PORT)),$(PORT),)

# Forget the market: delete the journal so the next `make dev` starts from an empty exchange.
reset:
	rm -f data/journal.jsonl

# Order-book REPL from increment 1 (no accounts, no fees).
repl:
	./gradlew -q --console=plain :backend:repl:run

# Clients (run each in its own terminal while `make dev` is running).
web:
	cd clients/web && npm install && npm run dev

mobile:
	cd clients/mobile && npm install && npx expo start

mobile-web:
	cd clients/mobile && npm install && npx expo start --web

# Regenerate TypeScript API types from api/openapi.yaml in both clients.
gen-api:
	cd clients/web && npm run gen:api
	cd clients/mobile && npm run gen:api

# Web end-to-end test (Playwright); needs `make dev` running.
e2e:
	cd clients/web && npx playwright test

clean:
	./gradlew clean
