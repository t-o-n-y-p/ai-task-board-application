# ai-task-board-application

Task board web application. Currently implements the boards management page (`/boards`) without authorization; all other functionality is out of scope for now.

## Tech stack

- Java 21, Gradle 9 (multi-module: `backend`, `frontend`), version catalog
- Spring Boot 4 (backend and frontend)
- PostgreSQL + Flyway migrations
- Spotless (code formatting/linting)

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