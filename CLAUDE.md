# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

- Tests: `./mvnw test` (one: `-Dtest='Class#method'`) and `npm test` (one: `npx jest <file>`). Run both and report both counts before saying done.
- Run: `SPRING_PROFILES_ACTIVE=demo ./mvnw spring-boot:run` (H2, no Docker) or `docker compose up -d db && ./mvnw spring-boot:run` (PostgreSQL); then http://localhost:8080.
- `pom.xml` dependencies are frozen (CHG ticket). Frontend stays plain JS/HTML/CSS: no build, no deps. Never edit applied Flyway migrations: add `V3__...sql` that runs on PostgreSQL 16 and H2.
- "Today" is pinned to 2026-09-21 through the injected `Clock` (`ClockConfig`): never use `LocalDate.now()`. Default range is the last 30 days ending today.
- Backend: thin controllers call repositories with inline SQL (`NamedParameterJdbcTemplate`, no JPA), return records, all `GET /api`. Count deliveries by `delivered_date` (on time if `<= promised_date`), orders by `ordered_at` (revenue excludes cancelled), tickets by `opened_at`.
- Frontend: DOM code lives in `initApp(document, fetchImpl)` in `app.js`. Jest harness `src/test/javascript/setup/loadApp.js` fakes `/api` with `FIXTURES`; every new `id` must go in `REGISTERED_IDS`. Tickets in `docs/tickets/` win over chat.
