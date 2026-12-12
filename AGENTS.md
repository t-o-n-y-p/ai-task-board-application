# AGENTS.md

## Specifications
All requirements live in the [`specs/`](specs/) folder. Read the relevant spec(s) **before** implementing any task, and follow them strictly:

| Spec | Area |
|---|---|
| `specs/entities.md` | Domain entities |
| `specs/board.md` | Board behavior |
| `specs/login.md` | Login |
| `specs/manage_boards.md` | Board management |
| `specs/navigation.md` | Navigation |
| `specs/technical.md` | Tech stack, tests, CI, deployment |

Do not duplicate spec content in this file or in code comments — refer to the specs as the source of truth.

## Versioned change documents
Requirement changes may arrive as versioned change documents (`specs/v2/changes.md`,
`specs/v3/changes.md`, etc.). Such a document is a **delta** relative to the main specs: it lists
only what changes. All other requirements, not affected by the changes listed in the document,
remain unchanged and must be respected. After the changes described in a document are implemented,
fold them into the corresponding main spec in `specs/` and delete the change document.

## Architecture
The current implementation structure (modules, packages, auth, database, deployment topology) is
documented in [`ARCHITECTURE.md`](ARCHITECTURE.md). Read it before making structural changes, and
update it whenever the architecture changes.

## Definition of Done
For each task, consider it **finished** only when:

1. The application can be run successfully in accordance with the deployment specs in `specs/technical.md`.
2. The app **starts and listens for requests**.

## Verification Rules
- Do **NOT** send test requests to the app — only verify that it boots and listens.
- Keep changes consistent with existing specs; if a task conflicts with a spec, flag it instead of silently deviating.