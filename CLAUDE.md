# agent-office

Web panel that shows live what Claude Code is doing, drawn as an isometric pixel-art office. Monorepo: `backend/` (Java 25, Spring Boot 4.2, Postgres) and `frontend/` (Svelte + Vite).

- `docs/plan.md` (in Spanish) is the source of truth for scope, domain model and milestones.
- `docs/adr/` explains why the main technical decisions were made.

Code, commits, issues, pull requests and UI text are in English.

## Commands

Backend, from `backend/`. Needs JDK 25 and Docker running.

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 25)   # macOS, if 25 is not the default
./mvnw verify                                      # all tests; must pass before any PR
./mvnw test -Dtest=ArchitectureTest                # a single test class
./mvnw spring-boot:run                             # starts the app and Postgres
```

Frontend, from `frontend/`. Node version in `.nvmrc`.

```bash
npm ci
npm run check    # types; `npm run build` does not check them
npm run build
npm run dev
```

## Architecture

Hexagonal, under `dev.perecollet.agentoffice`. `ArchitectureTest` enforces these rules: if it fails, fix the code, never the rule.

- `domain` depends only on the JDK. `domain/model` holds records and rules, `domain/port` the outbound interfaces.
- `application` has one `@Service` class per use case, with an `execute` method. From Spring it may only use `@Service` and `@Transactional`.
- `infrastructure/in` calls use cases directly (there are no inbound port interfaces); `infrastructure/out` implements ports. Neither knows the other.
- JPA entities live only in `infrastructure/out/persistence` and are mapped to the domain model.
- Controllers return their own response records, never domain types.

Copy the pattern of `GET /api/version`: `VersionController` → `GetAppVersion` → `AppVersionProvider` ← `BuildInfoVersionProvider`, with a test for each layer.

## Tests

Write the test first and see it fail.

| What | How |
| --- | --- |
| Domain | Plain JUnit and AssertJ |
| Use case | Mockito, mocking the ports |
| Controller | `@WebMvcTest` with the use case mocked |
| Persistence, or a full path | `@IntegrationTest` (real Postgres through Testcontainers) |

Do not add per-test configuration to an `@IntegrationTest` class: it starts another context and another container. Test methods are named in `snake_case`.

## Database

Flyway owns the schema and Hibernate only validates it. Never edit a migration that is already on `main`: add a new one.

## Workflow

- One branch and one pull request per issue, under about 400 changed lines, with `Closes #n` in the description.
- Branches: `feat/<n>-slug` for functionality, `fix/`, `chore/` for structure or tooling, `docs/`.
- Conventional Commits.
- `main` only accepts pull requests with the `backend` and `frontend` checks passing.
- If the result differs from `docs/plan.md`, update the plan in a separate `docs/` branch.

## Limits

- No Lombok: use records. ArchUnit cannot detect it, so nothing will warn you.
- Never store or log file contents, full prompts or secrets that come from hook events.
- Do not add dependencies or widen an issue's scope without asking.
- If something is unclear, do not guess: ask. When working alone on an issue, comment on it, label it `blocked` and stop.
