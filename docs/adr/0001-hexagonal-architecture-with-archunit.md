# 0001. Hexagonal architecture enforced with ArchUnit

Date: 2026-12-15 · Status: accepted

## Context

The rules that decide where each agent is and what it is doing are the core of the project, and they should be testable without a server or a database. Much of the code will be written by coding agents, so the boundaries must be checked by a machine and not only in review.

## Decision

- Three layers: `domain` (JDK only), `application` (use cases) and `infrastructure` (adapters).
- Outbound ports are interfaces in `domain/port`. There are no inbound port interfaces: controllers call the use case class directly.
- `application` may use Spring's `@Service` and `@Transactional`, and nothing else from Spring.
- `ArchitectureTest` checks these boundaries in every build.
- No Lombok in the backend.

## Consequences

- Domain tests are fast and need no framework.
- There is more code for simple features: a response record, a mapper and a port even when they look redundant.
- Without inbound interfaces, controllers depend on concrete use case classes. An interface with a single implementation would add nothing here.
- The Lombok ban is only a convention. Its annotations leave no trace in bytecode, so ArchUnit cannot reliably detect them.
