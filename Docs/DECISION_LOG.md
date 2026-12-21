# Decision Log – DevConnect (Engineering Knowledge Hub)

Record of critical technical decisions, alternatives considered, and trade-offs accepted. Add a new entry whenever another developer or reviewer could reasonably ask, "Why did you choose this instead of another option?"

## Decision Index
| ID | Decision | Status | Area |
| --- | --- | --- | --- |
| D-001 | Build as Java 21 OOP CLI without frameworks | Accepted | Architecture |
| D-002 | Use embedded SQLite (JDBC) behind repository interfaces | Accepted | Persistence |
| D-003 | Keep Cursor setup lean (`clean-code.mdc` + `git-workflow.mdc` only) | Accepted | Workflow |

---

## D-001: Plain Java 21 OOP CLI (No Spring Boot / Web Framework)
- **Status:** Accepted
- **Date:** 2026-12
- **Context:** The program focuses on practicing Clean Code (Chapters 1–10) and OOP design with minimal database persistence.
- **Decision:** Build the Engineering Knowledge Hub as a layered Java 21 CLI (`cli` → `service` → `repository` → SQLite).
- **Alternatives Considered:** Spring Boot REST API; in-memory collections only.
- **Why This Option:** Keeps design, boundaries, and testing visible in plain Java instead of hiding behavior behind framework boilerplate.
- **Trade-offs / Consequences:** No web UI or concurrent multi-user network access in this version; adding a REST layer later would sit beside `cli` while reusing `service` and `repository`.

## D-002: Embedded SQLite via JDBC Behind Repository Interfaces
- **Status:** Accepted
- **Date:** 2026-12
- **Context:** Need real relational persistence (categories, articles, versions, ratings, encounters) with simple local setup.
- **Decision:** Use SQLite via JDBC, keep SQL inside repository classes, use parameterized `PreparedStatement` queries, enable `PRAGMA foreign_keys = ON` on every connection, and use `jdbc:sqlite::memory:` for isolated unit tests.
- **Alternatives Considered:** JSON/CSV flat files; PostgreSQL/MySQL server.
- **Why This Option:** Provides foreign keys, constraints, and transactions without requiring an external database server.
- **Trade-offs / Consequences:** SQLite disables foreign-key enforcement unless enabled per connection; heavy concurrent writes would later require swapping repository implementations to PostgreSQL.

## D-003: Minimal Cursor Rule Setup
- **Status:** Accepted
- **Date:** 2026-12
- **Context:** Large stacks of AI rules increase maintenance and dilute focus during coding chats.
- **Decision:** Keep only `.cursor/rules/clean-code.mdc` and `.cursor/rules/git-workflow.mdc`, paired with `.cursorignore`, `.editorconfig`, `.gitignore`, `Docs/`, and this decision log.
- **Alternatives Considered:** Splitting into 7+ scoped rules and workflow files up front.
- **Why This Option:** Easier to maintain and audit; keeps focus on writing and understanding the module first.
- **Trade-offs / Consequences:** SQLite safety, role checks, and CLI consistency rely more on disciplined review and this log until specific recurring gaps warrant a new rule.

---

## Upcoming Decisions to Record as You Build
- [ ] **Password storage:** Hashing algorithm and salt handling.
- [ ] **Article versioning:** Full content snapshot per revision vs storing deltas.
- [ ] **Deletion policy:** Soft delete/archive vs hard delete with cascade rules.
- [ ] **Role enforcement:** Exact permission matrix enforced inside service methods.
- [ ] **Transaction boundaries:** Which multi-table writes run atomically.
- [ ] **Search implementation:** Case-insensitive `LIKE` queries vs SQLite FTS.
- [ ] **Error handling:** Domain exception hierarchy and CLI error mapping.

## Entry Template (copy above when adding a new decision)
## D-004: Short Decision Title
- **Status:** Proposed | Accepted | Superseded by D-00X
- **Date:** YYYY-MM
- **Context:** Problem or constraint that forced this choice.
- **Decision:** Chosen approach.
- **Alternatives Considered:** Other realistic options evaluated.
- **Why This Option:** Core reason(s) it fits best right now.
- **Trade-offs / Consequences:** Limitations, risks, or follow-up care required.