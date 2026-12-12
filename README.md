# ai-task-board-application

Task board web application. Implements user login/authorization (`/login`), the boards management
page (`/boards`) and the board page (`/board/{id}`) with columns, cards, card editing/moving,
label and assignee autocomplete, filters, and real-time updates over SSE. The backend additionally
supports placing one card on up to 2 boards with shared content (the cap from `specs/entities.md`):
the card details modal has an
"attach to another board" button (board-name autocomplete + column dropdown, backed by
`POST /api/boards/{id}/cards/{cardId}/place` and `GET /api/boards/suggestions`), and edits are
reflected on every board hosting the card in real time. See `specs/` for the
requirements and `ARCHITECTURE.md` for the implementation structure.

## Tech stack

- Java 21, Gradle 9 (multi-module: `backend`, `frontend`), version catalog
- Spring Boot 4 (backend and frontend), Spring Security (session-based authentication)
- PostgreSQL + Flyway migrations
- Spotless (code formatting/linting)

## Authorization model

- Session cookie established by the backend on `POST /api/auth/login`; sessions are stored in
  PostgreSQL (Spring Session), so they survive backend restarts.
- Per `specs/login.md`: a username of 2–16 Latin letters (case-insensitive) and a password of at
  least 8 characters; if no user exists with the given name, the user is created and logged in
  immediately. Passwords are stored only as BCrypt hashes.
- All board endpoints (`/api/boards`) require an authenticated session; unauthenticated requests
  receive HTTP 401 and the frontend redirects to `/login`.
- `GET /api/auth/me` returns the current user; `POST /api/auth/logout` ends the session.

## Running

Requirements: Docker with Compose. The stack starts out of the box with safe
local-development database defaults (`boardapp`/`boardapp`/`boardapp`); to
override them, copy `.env.example` to `.env` and set real values (do not use
the defaults in production).

```bash
docker compose up --build
```

- Frontend (boards page): http://localhost:8081/boards
- Backend REST API: http://localhost:8080/api/boards

Database data is stored in the `db-data` Docker volume and survives restarts.

## Demo data

On the **first start** the backend seeds demo data (see
`backend/src/main/java/com/taskboard/backend/user/DemoDataInitializer.java`): 2 users, 2 boards
(3 columns each) and 20 cards with assignees and labels.

Whether the demo data was already seeded is recorded in the `demo_data_state` table
(`V5__demo_data_marker.sql`), and the marker is inserted atomically in the same statement flow as
the data itself. This has two consequences:

* the demo data is seeded exactly once, so restarting the stack never duplicates it;
* a user who logs in before the backend finishes seeding does not lose the demo data — per
  `specs/login.md` that login creates the user automatically, and relying on "the database must be
  empty" would have skipped the seeding forever, leaving an empty boards page.

Existing data is never modified: the demo users are created only if no user with those names exists
yet, and an existing account keeps its own password.

### Test users

| User name | Password |
|---|---|
| `alice` | `demo1234` |
| `bob` | `demo1234` |

User names are case-insensitive, so `Alice` works as well. The passwords are stored only as BCrypt
hashes; override them without touching the code with `DEMO_ALICE_PASSWORD` / `DEMO_BOB_PASSWORD` in
`.env`, and set `DEMO_DATA_ENABLED=false` to start without any demo data.

### Test boards

| Board | Columns | Cards |
|---|---|---|
| `Product backlog` | `Backlog` (5 cards), `In progress` (3), `Done` (2) | 10 |
| `Personal` | `Ideas` (3 cards), `Today` (4), `Later` (3) | 10 |

Cards carry descriptions, assignees (`alice` / `bob`) and labels chosen from `bug`, `feature`,
`urgent`, `design`, `backend`, `frontend`, `docs` — enough to try the card modal, the assignee and
label autocomplete, and the filter window right after the first start.

To get a completely fresh database with the demo data again:

```bash
docker compose down -v   # removes the db-data volume
docker compose up --build
```

## Checking the synchronization cases

`specs/board.md` («Синхронизация») lists three conditions that must be covered with tests. All three
are automated in `backend/src/test/java/com/taskboard/backend/board/BoardSyncTest.java`, which runs
against a real PostgreSQL started with Testcontainers.

Run them with:

```bash
./gradlew :backend:test --tests com.taskboard.backend.board.BoardSyncTest
```

or as part of the whole suite with `./gradlew build`. Docker must be running — the tests start their
own PostgreSQL container.

| Case from `specs/board.md` | Test method | What it checks |
|---|---|---|
| Simultaneous movement of the same card, or of two different cards, must not make cards disappear or duplicate | `simultaneousMovesOfTheSameCardDoNotMakeItDisappearOrDuplicate`, `simultaneousMovesOfTwoDifferentCardsDoNotMakeAnyCardDisappearOrDuplicate` | Two threads move cards at the same moment; afterwards every card is present exactly once, the moved card is in one of the target columns, and positions inside each column are contiguous `0..n-1` |
| Simultaneous change of a card's content and of its position in the column must keep all changes | `simultaneousContentEditAndPositionChangeOfACardBothSurvive` | One thread renames the card (with new description and labels) while another moves it inside the column; both the content and the new position survive |
| After a connection interruption the board must show the actual state once the connection is restored | `afterInterruptionTheRefetchedBoardReflectsTheActualState` | A stale snapshot is taken, other users edit/move/create cards while the client is "offline", then the client refetches the board and sees every change |

Concurrency is produced by the helper `runConcurrently(...)`, which releases both actions from two
threads at the same moment, so the tests exercise real database locking (the backend serializes card
mutations per board with a pessimistic lock on the board row).

### Manual check in the browser

To reproduce the same situations by hand, start the stack and open the board page in two browser
windows (for example a regular window and a private one, logged in as `alice` and `bob`):

```bash
docker compose up --build
```

1. **Simultaneous moves** — drag the same card in both windows to different columns at (almost) the
   same moment. The card must appear exactly once, in one of the target columns; no card may vanish.
2. **Content plus position** — in one window open the card and edit its name/description/labels, and
   in the other drag that same card to another position of the column. After both operations the card
   must keep the edited content *and* the new position.
3. **Connection interruption** — in the DevTools *Network* panel switch the throttling mode to
   `Offline` for the window (or stop the backend with `docker compose stop backend`), make changes in
   the other window, then restore the connection. The "Нет соединения" banner appears at the top, and
   after the connection is restored the banner is replaced by "Соединение восстановлено" for 5
   seconds while the board refetches and shows the state created while it was offline.

Changes made by another user also arrive in real time over SSE
(`GET /api/boards/{id}/events`), so both windows normally stay in sync without a reload.

## Building locally

```bash
./gradlew spotlessApply   # format code
./gradlew build           # build and run checks
```

## CI

GitHub Actions (`.github/workflows/ci.yml`) runs `spotlessCheck` and the full
build with tests on every push.