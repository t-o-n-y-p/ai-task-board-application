# Architecture

This document describes **how** the application is built. **What** it must do is defined by the
specs in [`specs/`](specs/) — they remain the source of truth for requirements; this file only
describes implementation structure and should be updated whenever the structure changes.

## Overview

The application is a task board tool. Currently implemented: user login/authorization, board
management, the board page with columns, card creation/editing/deletion, moving cards between/within
columns, and card filtering by assignee/labels (`/login`, `/boards`, `/board/{id}`). Label and
assignee autocomplete and real-time card updates via SSE are in place. The multi-board card model
(specs/entities.md, specs/board.md «Карточка на нескольких досках») is implemented end to end:
a card's content is decoupled from its per-board placement, so one card can be placed on up to 2
boards with shared content (the cap from specs/entities.md); the backend offers board-name
suggestions, rejects attaching beyond the cap, and notifies every board hosting a card when its
shared content changes; the card details modal shows an "attach to another board" action with
board-name autocomplete and a column dropdown of the picked board, hidden once the card reached
the cap.

It is a two-service system with a shared PostgreSQL database:

```
Browser ──► Frontend service (:8081)        Browser ──► Backend API (:8080)
            static HTML/JS pages    API        REST /api/**  ──► PostgreSQL (:5432)
```

- **`backend/`** — Spring Boot 4 REST API. Owns all data, business logic, and authentication.
- **`frontend/`** — Spring Boot 4 app that serves plain static HTML/CSS/JS (no JS framework, no
  build step for the UI) and forwards API calls to the backend from the browser. The two services
  are separate Gradle subprojects and separate Docker containers.

## Backend (`backend/`)

Package layout under `com.taskboard.backend`:

| Package | Contents |
|---|---|
| `board` | `Board` entity (UUID4 id, name), `BoardRepository` (incl. pessimistic-lock query and case-insensitive prefix search for suggestions), `BoardService` (paginated list with stable sort, create/rename/delete, name suggestions — at most 5, optionally excluding one board); `BoardColumn` entity (name, board id, zero-based position), `BoardColumnRepository`, `BoardColumnService` (list in position order, create with the max-8-columns limit, rename, delete with renumbering and cleanup of card content that lost its last placement), `BoardColumnNotFoundException`; `Card` entity (**content only**: name, description, assignee id), `CardRepository`, `CardPlacement` entity (per-board placement of a card: board id, column id, zero-based position; unique per card+board, **capped at 2 boards per card** (`CardService.MAX_BOARDS_PER_CARD`) — specs/entities.md), `CardPlacementRepository`, `CardService` (list by board/column, create/update with label replacement, move between/within columns, delete with renumbering, and `place` attaching a card to another board's column — all acting on the card's placement on the given board; deleting a card removes its placement and deletes the shared content only when no placement remains; update/move/delete/place take a pessimistic write lock on the (target) board row so concurrent changes are serialized per board), `CardNotFoundException`; `Label` entity (name, unique), `LabelRepository`, `LabelService` (find-or-create, suggestions); `CardLabel` join entity (composite key card+label), `CardLabelRepository` |
| `user` | `User` entity (UUID4 id, name stored lowercased, BCrypt `passwordHash`), `UserRepository` (incl. prefix search for autocomplete), `UserService` (login-or-register per `specs/login.md`), `InvalidCredentialsException`, `DemoDataInitializer` (`ApplicationRunner` that seeds the demo data — 2 users, 2 boards, 20 cards — exactly once, guarded by the `demo_data_state` marker) |
| `web` | `BoardController` (`/api/boards`, `GET /api/boards/suggestions` for board-name autocomplete), `BoardColumnController` (`/api/boards/{id}/columns`), `CardController` (`/api/boards/{id}/cards`, `/api/boards/{id}/columns/{cid}/cards`, `PUT /api/boards/{id}/cards/{cardId}` for editing, `PUT /api/boards/{id}/cards/{cardId}/move` for moving, `POST /api/boards/{id}/cards/{cardId}/place` for attaching the card to another board+column, `DELETE /api/boards/{id}/cards/{cardId}` for deletion), `LabelController` (`/api/labels/suggestions`, `POST /api/labels`), `UserSuggestionController` (`/api/users/suggestions`), `AuthController` (`/api/auth/login|me|logout`), `BoardEventsController` (SSE `/api/boards/{id}/events`), `BoardEventPublisher` (per-board SSE hub, publishes `columns-changed` and `cards-changed`; on content edit/delete it publishes to **every** board hosting the card so multi-board cards stay in sync without a reload), `ApiExceptionHandler` (maps domain exceptions to JSON `{timestamp,status,error,message}`) |
| `config` | `SecurityConfig` (Spring Security session auth; only `/api/auth/login` is public), `WebConfig` (`CorsConfigurationSource` bean, credentials allowed for the frontend origin), `DemoDataConfig`/`DemoDataProperties` (bind `app.demo-data.*`: whether demo data is seeded and the demo users' passwords, both from the environment), `DemoDataState`/`DemoDataStateRepository` (the `demo_data_state` marker table and its atomic `claimIfAbsent()` insert) |

## Tests

Backend integration tests live in `backend/src/test/java` and run against a **real PostgreSQL
started with Testcontainers** (specs/technical.md forbids in-memory databases for tests). The
Spring context is a plain `@SpringBootTest` with the container's JDBC URL/credentials injected via
`@DynamicPropertySource`; Flyway migrations and Spring Session's schema are created by the app
itself on startup.

`board/BoardSyncTest` covers the three synchronization conditions from specs/board.md
(«Синхронизация»): concurrent moves (same card / two cards), concurrent content edit + move, and
the refetch-after-interruption behaviour. Concurrency is exercised with two threads released by a
`CountDownLatch`, which also verifies the pessimistic board-row lock in `CardService`.

`user/DemoDataInitializerTest` verifies the demo data seeded on the first start: 2 users, 2 boards,
20 cards, contiguous positions, and BCrypt-hashed passwords. It also covers the regression where a
user registered through the automatic first-login flow made the seeding skip forever, leaving an
empty boards page, and that seeding stays idempotent across restarts. README.md documents the demo
users, the demo boards and how to check the synchronization cases both automatically and by hand.

Key decisions:

- **Persistence:** Spring Data JPA with `ddl-auto: validate`; schema changes happen exclusively
  through Flyway migrations in `src/main/resources/db/migration` (`V1__create_boards.sql`,
  `V2__create_users.sql`, `V3__create_columns.sql`, `V4__create_cards_and_labels.sql`,
  `V5__demo_data_marker.sql`, `V6__card_placements.sql`). Never let
  Hibernate alter the schema. Columns live in the `board_columns` table ("column" is SQL-reserved)
  and cascade-delete with their board. Labels are global
  (not scoped to a board) and linked to cards via the `card_labels` join table. A card's content is
  stored in `cards`, while its location on a board lives in `card_placements` (card + board +
  column + position, at most one placement per board and at most 2 boards per card enforced in the
  application layer), so the
  same card can be placed on up to 2 boards with shared content (specs/entities.md);
  placements cascade-delete with their card, board, or column, and `CardService` deletes card
  content that lost all of its placements.
- **Authentication:** HTTP sessions (a `JSESSIONID` cookie) backed by **PostgreSQL via Spring
  Session** (`spring-boot-starter-session-jdbc`, schema created by Spring Session itself — it is
  not a Flyway migration), so sessions **survive backend restarts**. The session is established by
  `POST /api/auth/login` with session-fixation protection. Passwords are stored only as BCrypt
  hashes. CSRF protection is disabled deliberately: the API is same-site (frontend and backend are
  sibling ports on the same host), so protection relies on the `SameSite=Lax` cookie plus the
  strict CORS origin allowlist.
- **Authorization:** every endpoint except `POST /api/auth/login` requires an authenticated
  session; unauthenticated API requests receive a JSON 401, and the frontend redirects to `/login`.
- **CORS note:** the browser preflights JSON requests, so `WebConfig` must keep
  `setAllowedHeaders(List.of("*"))` — a null `allowedHeaders` makes Spring reject preflights that
  request the `content-type` header.

## Frontend (`frontend/`)

- `FrontendApplication` + `UiConfig` (view forwards: `/` and `/boards` → `index.html`, `/login` →
  `login.html`, `/board/{id}` → `board.html`, `/api` → `api_doc.html`) + `AppConfigController`
  (serves `/config.js`, injecting the backend URL so no endpoint is hardcoded in the UI).
- `src/main/resources/static/` holds the entire UI: `index.html`/`app.js` (board management),
  `login.html`/`login.js` (login), `board.html`/`board.js` (board page: columns, cards, card
  creation/editing modal with assignee/label autocomplete, a read-only card details modal opened on
  card click (with an "edit" button leading to the form and an "attach to another board" button,
  hidden once the card is already on 2 boards,
  opening a modal with board-name autocomplete (`/api/boards/suggestions`, current board excluded)
  and a column dropdown of the picked board, submitting to `POST /api/boards/{id}/cards/{cardId}/place`),
  card deletion with confirmation,
  drag & drop card moving, card filtering
  window, real-time updates), `api_doc.html` (read-only API reference served at `/api`, with no links to or from it per `specs/navigation.md`), `styles.css`. All API calls
  go through a small `api()` helper that sends `credentials: "include"` and redirects to `/login`
  on any 401.
- **Real-time updates:** the board page keeps an SSE connection
  (`EventSource` with credentials) to `GET /api/boards/{id}/events`; on `columns-changed` or
  `cards-changed` it refetches the authoritative board state. SSE errors drive the
  connection-lost/restored banner (EventSource reconnects automatically).
- The frontend has no database access and no server-side logic beyond routing and config — it is a
  static host for the browser-side app.

## Build, tooling, and CI

- **Gradle 9** multi-module build (`settings.gradle.kts`), Java 21 toolchain, dependency versions
  in `gradle/libs.versions.toml`.
- **Spotless** (palantirJavaFormat) is applied to all subprojects; `spotlessCheck` runs in CI, so
  run `./gradlew spotlessApply` before committing.
- **CI** (`.github/workflows/ci.yml`): on every push runs `spotlessCheck` and `build`.
- Each service has its own `Dockerfile` that builds the boot jar with Gradle inside the image.

## Runtime topology (`compose.yaml`)

Three containers, all configuration supplied via environment variables (see `.env.example`).
`docker compose up` works out of the box using safe local-development defaults for
`POSTGRES_DB`/`POSTGRES_USER`/`POSTGRES_PASSWORD` (`boardapp`); real deployments must override
them via environment variables or `.env`:

| Container | Port | Notes |
|---|---|---|
| `db` (postgres:17) | internal only | data in a named volume (`db-data`), health-gated |
| `backend` | 8080 | runs Flyway migrations on startup; waits for a healthy `db` |
| `frontend` | 8081 | serves `/config.js` with `BACKEND_URL` (default `http://localhost:8080`), which the **browser** uses to call the backend directly |

The frontend origin (`FRONTEND_ORIGIN`, default `http://localhost:8081`) is passed to the backend
and is the only CORS origin it accepts.

## Adding new functionality

The typical pattern for a new domain feature (e.g. board columns/cards):

1. Add/extend a Flyway migration for the schema.
2. Add the entity, repository, and service under a new `com.taskboard.backend.<feature>` package.
3. Expose it via a controller in `com.taskboard.backend.web` (it is automatically protected by
   authentication — no extra security wiring needed).
4. Extend the static UI in `frontend/src/main/resources/static/`.

Keep specs, this file, and the code in sync: if a task changes the structure, update
ARCHITECTURE.md; if it changes behavior, the spec must change first.