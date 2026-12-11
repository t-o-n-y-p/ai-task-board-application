# ai-task-board-application

Task board web application. Currently implements the boards management page (`/boards`), the board
page with columns (`/board/{id}`, card functionality not implemented yet), and user
login/authorization (`/login`). All other functionality is out of scope for now.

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

Requirements: Docker with Compose, and a `.env` file with database credentials
(copy `.env.example` to `.env` and fill in real values — credentials are never
hardcoded in the project):

```bash
docker compose up --build
```

- Frontend (boards page): http://localhost:8081/boards
- Backend REST API: http://localhost:8080/api/boards

Database data is stored in the `db-data` Docker volume and survives restarts.

## Building locally

```bash
./gradlew spotlessApply   # format code
./gradlew build           # build and run checks
```

## CI

GitHub Actions (`.github/workflows/ci.yml`) runs `spotlessCheck` and the full
build with tests on every push.