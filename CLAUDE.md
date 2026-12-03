# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this repo is

Workshop template ("Claude Code, zero to expert") wrapped around a sample app, **ops-dashboard**: a read-only operations dashboard for the fictional company Marlowe & Finch. Tickets live in `docs/tickets/` (TODO-231 theme toggle, TODO-232 parameter validation, TODO-233 `/api/summary`); lab instructions in `workshop/`; templates for hooks, skills, subagents and CI in `docs/examples/`. When a ticket and a chat instruction disagree, the ticket file wins: say so.

## Commands

```bash
./mvnw test                                   # Java suite (25 tests, JUnit 5 + H2, no DB needed)
./mvnw test -Dtest=DashboardControllerTest    # one class
./mvnw test -Dtest='DashboardControllerTest#healthReportsUpAndTheFixedToday'   # one method
npm install                                   # once
npm test                                      # frontend suite (45 tests, Jest + jsdom)
npx jest src/test/javascript/render.test.js   # one file
npx jest -t 'part of a test name'             # by name

SPRING_PROFILES_ACTIVE=demo ./mvnw spring-boot:run   # app on in-memory H2, http://localhost:8080
docker compose up -d db && ./mvnw spring-boot:run    # app on PostgreSQL 16 (default profile)
docker compose down -v                               # wipe the DB; Flyway re-seeds on next start
python3 tools/make_seed.py                           # regenerate seed SQL, CSV and git-ignored answer key
```

No linter or formatter is configured. Maven wrapper only; no local Maven needed.

## Definition of done

- Run both suites (`./mvnw test` and `npm test`) and report both counts.
- Any new element `id` in `index.html` must be added to `REGISTERED_IDS` in `src/test/javascript/setup/loadApp.js`; `harness.test.js` fails otherwise.
- Restart the app so the change can be checked at http://localhost:8080.

## Constraints

- **`pom.xml` dependencies are frozen**: changes require a CHG ticket. Do not add or bump dependencies.
- Frontend has no build step and no framework: keep it plain JS/HTML/CSS, no npm runtime dependencies.
- Do not edit applied Flyway migrations (`V1__schema.sql`, `V2__seed.sql`); add a new `V3__...sql`. Editing an applied one breaks Flyway's checksum on an existing PostgreSQL volume. SQL must run unchanged on both PostgreSQL 16 and H2 in PostgreSQL mode.

## Architecture

**"Today" is pinned to 2026-09-21** (`ops.today` in `application.properties`, exposed as a `Clock` bean by `ClockConfig`). Seed data covers the 90 days before it. Always derive dates from the injected `Clock`, never `LocalDate.now()`; tests and fixture numbers depend on it. Every default range is "last 30 days ending today" (`DateRange.resolve`).

**Backend** (`src/main/java/com/marlowefinch/ops/`): Spring Boot 3.2, Java 17. Thin `@RestController`s per area call two repositories that use `NamedParameterJdbcTemplate` with inline SQL text blocks (no JPA, no service layer) and return Java records. All endpoints are `GET` under `/api`, taking `from`/`to` ISO dates (and `limit` for late deliveries). `DateRange` deliberately does no validation: a bad date is a 500, `from > to` returns empty. That is TODO-232, and `DashboardControllerTest#malformedFromCurrentlyProducesA5xx` documents the current behaviour.

Counting conventions (shared by the SQL, the seed generator and the answer key; keep them consistent in any new query):
- deliveries are counted by `delivered_date` (in-transit ones, with NULL `delivered_date`, are never counted); on time means `delivered_date <= promised_date`;
- orders are counted by `ordered_at`; revenue excludes `cancelled` orders;
- tickets are counted by `opened_at`.

**Profiles**: `postgres` is the default (`DATABASE_URL`/`DATABASE_USER`/`DATABASE_PASSWORD` override it); `demo` is H2 in memory with the same migrations. Java tests always run with `@ActiveProfiles("demo")`.

**Frontend** (`src/main/resources/static/`): `app.js` is one IIFE. Everything that touches the DOM lives inside `initApp(document, fetchImpl)`; pure helpers (`formatRate`, `formatMoney`, `barWidths`, `applyPreset`, `daysUntil`) and `createApi` sit outside it. Under Node it exports via `module.exports`; in the browser it sets `window.OpsDashboard` and starts on `DOMContentLoaded`. Charts are inline SVG built with `createElementNS`. Colours are currently hardcoded in `style.css`, including chart fills.

**Frontend tests**: `loadApp()` in `src/test/javascript/setup/loadApp.js` loads `index.html` into jsdom, swaps `fetch` for an in-memory fake of every `/api` endpoint (`FIXTURES`, numbers taken from the seed answer key), then requires `app.js` and calls `initApp`. New endpoints the page calls need a fixture there.

**Data**: `tools/make_seed.py` is the source of the seed (`V2__seed.sql`), `docs/data/deliveries-last-30-days.csv` and `docs/data/ANSWER-KEY.md` (git-ignored). The data is built so that the carrier Kessler Logistics is visibly late.

**Database access for Claude**: `.mcp.json` registers a read-only `postgres` MCP server against the local compose DB (`postgresql://ops:ops@localhost:5432/ops`). Without Docker, use the CSV.
