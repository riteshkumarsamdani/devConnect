# Decision Log – DevConnect (Engineering Knowledge Hub)

Record of critical technical decisions, alternatives considered, and trade-offs accepted. Add a new entry whenever another developer or reviewer could reasonably ask, "Why did you choose this instead of another option?"

## Decision Index
| ID | Decision | Status | Area |
| --- | --- | --- | --- |
| D-001 | Build as Java 21 OOP CLI without frameworks | Accepted | Architecture |
| D-002 | Use embedded SQLite (JDBC) behind repository interfaces | Accepted | Persistence |
| D-003 | Keep Cursor setup lean (`clean-code.mdc` + `git-workflow.mdc` only) | Accepted | Workflow |
| D-004 | Keep SQLite default `ON DELETE NO ACTION` until a deletion story defines cascade or restrict rules | Approved | Persistence |
| D-005 | Store passwords with PBKDF2-HMAC-SHA256 | Accepted | Security |
| D-006 | Centralize authorization in `AccessPolicy`; ADMIN is administration-only | Accepted | Security |
| D-007 | Create-article transaction boundary | Accepted | Persistence |
| D-008 | Case-insensitive `LIKE` search instead of SQLite FTS5 | Accepted | Persistence |
| D-009 | Transactional article edit with full-text plain snapshots | Accepted | Persistence |
| D-010 | Transactional verification decision and dedicated status update | Accepted | Persistence |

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

## D-004: Default SQLite foreign-key delete behaviour
- **Status:** Approved
- **Date:** 2026-12
- **Context:** The ER diagram defines foreign-key relationships but does not specify cascade-delete behaviour. Hard deletion is outside the current MVP scope.
- **Decision:** Keep SQLite's default `ON DELETE NO ACTION` behaviour until a deletion-related story explicitly defines cascade or restrict rules.
- **Alternatives Considered:** `ON DELETE CASCADE` for child rows; `ON DELETE RESTRICT` declared explicitly on every foreign key.
- **Why This Option:** The current ER diagram does not specify cascade-delete behaviour. Hard deletion is outside the current MVP scope. Introducing cascade rules without an established business requirement could cause unintended data loss. Future deletion stories should define the required behaviour explicitly.
- **Trade-offs / Consequences:** Parent rows cannot be removed while child rows still reference them. A later deletion story must choose cascade, restrict, or soft-delete rules before any hard-delete feature is added.

## D-005: PBKDF2-HMAC-SHA256 password storage
- **Status:** Accepted
- **Date:** 2026-12
- **Context:** Registration must persist a password verifier and never store, print, or log the plain password. Sign-in later needs a stored format that can be verified without recovering the original password.
- **Decision:** Hash passwords with PBKDF2-HMAC-SHA256 using 600,000 iterations, a cryptographically secure random 16-byte salt per password, and a 256-bit derived key. Store the result as `iterations:salt:hash`, with salt and derived key encoded in Base64. Verify with constant-time comparison. Accept stored iteration counts from 1 through 10,000,000 so older hashes remain verifiable, and reject malformed or unsupported stored hashes without running PBKDF2. Never persist plain-text passwords.
- **Alternatives Considered:** bcrypt, scrypt, or Argon2 through an extra library; unsalted hashes; accepting any positive stored iteration count.
- **Why This Option:** PBKDF2-HMAC-SHA256 is available in the Java 21 standard library, needs no new dependency, and matches the required `iterations:salt:hash` format. 600,000 iterations follows the current OWASP recommendation for this algorithm. The 10,000,000 verification cap leaves room for a later cost increase while bounding CPU work on a corrupted stored value.
- **Trade-offs / Consequences:** PBKDF2 is easier to accelerate with specialized hardware than memory-hard algorithms. Raising the production iteration count later remains possible because verification reads the stored count, provided it stays within the 10,000,000 maximum. `ConsoleIO.readPassword()` still returns a `String`, so the CLI boundary cannot wipe every in-memory copy of the password.

## D-006: Central AccessPolicy and ADMIN Administration-Only Permissions
- **Status:** Accepted
- **Date:** 2026-12
- **Context:** Signed-in users must see and perform only the operations allowed for their role. Reviewer inherits Developer permissions. Admin is administration-only and must not create, edit, rate, encounter, or verify articles. Menu visibility alone is not a sufficient control.
- **Decision:** Centralize authorization rules in the `AccessPolicy` service. Developer and Reviewer can perform authoring operations. Reviewer inherits Developer permissions and can perform review operations. Admin has administration-only permissions and does not inherit Developer or Reviewer permissions. Reviewer and Admin can access operations explicitly designated for both roles. Menus display only functionality delivered in the current implementation scope. Future business services must enforce authorization through `AccessPolicy`, independently of menu visibility.
- **Alternatives Considered:** Duplicate role checks in each menu and service; hide forbidden options in the CLI without service-layer enforcement; let Admin inherit Developer or Reviewer permissions.
- **Why This Option:** Centralized authorization avoids duplicated role checks and provides a consistent enforcement point as new business services are implemented. Separating Admin permissions prevents accidental access to article authoring and review functionality.
- **Trade-offs / Consequences:** Later stories must call `AccessPolicy` from business services rather than relying on menu composition. Role menus currently list only delivered operations, so new features must be added to the matching menu and to the policy together.

## D-007: Create-article transaction boundary
- **Status:** Accepted
- **Date:** 2026-12
- **Context:** Creating an article involves tags, article data, solutions, snippets and article-tag relationships.
- **Decision:** Resolve tags and persist the complete article aggregate inside one `TransactionManager.inTransaction()` boundary.
- **Alternatives Considered:** Resolve or insert tags before opening the transaction; persist the article first and write tags, solutions, and snippets in later independent operations.
- **Why This Option:** A failure during aggregate persistence must roll back all related writes, including newly created tags.
- **Trade-offs / Consequences:** Tag lookup and creation share the article write transaction. Later multi-table writes, such as article edits, still need their own recorded transaction boundaries.

## D-008: Case-Insensitive `LIKE` Search Instead of SQLite FTS5
- **Status:** Accepted
- **Date:** 2026-12
- **Context:** Keyword search must match substrings (including literal `%`, `_`, and `\`) across 9 article, solution, snippet-explanation, and tag columns without duplicating articles or inflating query complexity.
- **Decision:** Use parameterized `LOWER(col) LIKE ? ESCAPE '\'` across `LEFT JOIN`s with `SELECT DISTINCT`, escaping `\`, `%`, and `_` in `LikePattern.contains`.
- **Alternatives Considered:** SQLite FTS5 virtual table with triggers/sync logic; Java-side filtering after loading all articles.
- **Why This Option:** Zero extra schema tables or index-sync triggers for an internal single-user CLI knowledge base, exact substring matching (including punctuation like `100%` and `a\b`), and clean parameterization inside `SqliteSearchRepository`.
- **Trade-offs / Consequences:** Leading `%` wildcards and `LOWER(...)` force full table scans and fold ASCII case only. A larger corpus or ranked relevance search would justify migrating `SqliteSearchRepository` to FTS5 without changing `SearchService` or `SearchFlow`.

## D-009: Transactional article edit with full-text plain snapshots
- **Status:** Accepted
- **Date:** 2026-12
- **Context:** Editing an article must preserve earlier text, advance the version without gaps, reset status to `UNVERIFIED`, and keep history and live content atomic (BR-04, BR-05, BR-06, FR-17). The ER diagram defines a single `snapshot` column in `article_versions`.
- **Decision:** Keep no synthetic `v1` row in `article_versions` at creation (Q9). Route every edit through `ArticleRevisionWriter.saveRevision` inside one `TransactionManager` boundary: format the previous article state with `ArticleSnapshotFormatter` using `\n` line breaks, insert `article_versions` for version `N` first, then update `articles` to version `N + 1` and `UNVERIFIED` via the immutable `Article.withRevisedContent` copy. Keep `author_id`, `category_id`, `created_at`, solutions, tags, and contributors unchanged during body edits; extend `ArticleRevisionWriter` inside the same transaction when adding contributor recording. Reject unchanged edits (`No changes to save`) and blank change notes before any write.
- **Alternatives Considered:** Storing field-level diffs/deltas; inserting a `v1` history row at article creation; updating `articles` before inserting history; opening the transaction in `EditArticleFlow`.
- **Why This Option:** Full snapshots match the ER diagram (Q8) and render older versions directly without reconstructing state across rows. Writing history before the update matches FR-17, and `ArticleRevisionWriter` centralizes the BR-05 rollback boundary for both unit tests and `EditTransactionIT`.
- **Trade-offs / Consequences:** Snapshots duplicate solution and snippet text on each revision, and `ImmediateTransactionManager` unit tests cannot prove rollback on their own—SQLite integration tests (`EditTransactionIT`) carry that proof. Later solution/snippet/tag edits (E07-S02) and contributor writes (E07-S03) must go through `ArticleRevisionWriter` instead of bypassing it.

## D-010: Transactional verification decision and dedicated status update
- **Status:** Accepted
- **Date:** 2026-12
- **Context:** Reviewers mark articles `VERIFIED` or return them to `UNVERIFIED` with a required note (FR-20, BR-03, Q15). Live article status and the verification audit trail must stay consistent, and verification must not alter body fields, `current_version`, `updated_at`, `article_versions`, or `article_contributors`.
- **Decision:** In `VerificationService.setStatus`, enforce reviewer permission, non-null status, article existence, non-author eligibility (`Article.canBeVerifiedBy`), and non-blank note, then insert a `verifications` row and call `ArticleRepository.updateVerificationStatus` inside one `TransactionManager` boundary. Re-verification appends a new row. Capture `reviewed_at` with `LocalDateTime.now()`.
- **Alternatives Considered:** Reusing `ArticleRepository.updateContent`; updating only `articles.verification_status`; writing the two tables without a transaction; injecting `Clock`.
- **Why This Option:** `updateVerificationStatus` updates only `verification_status` so stale article objects cannot overwrite body or version columns. One transaction keeps the audit record and live status aligned when either write fails, proven by SQLite triggers in `VerificationFlowIT`.
- **Trade-offs / Consequences:** Immediate-transaction unit tests cannot prove rollback alone; `VerificationFlowIT` carries that proof. `LocalDateTime.now()` matches `ArticleRevisionWriter` and keeps `VerificationService` free of `Clock` plumbing until a time-sensitive story (such as E09 encounters) requires it.

---

## Upcoming Decisions to Record as You Build
- [x] **Password storage:** Hashing algorithm and salt handling.
- [x] **Article versioning:** Full content snapshot per revision vs storing deltas.
- [ ] **Deletion policy:** Soft delete/archive vs hard delete with cascade rules.
- [x] **Role enforcement:** Exact permission matrix enforced inside service methods.
- [x] **Transaction boundaries:** Create article is recorded in D-007; article edit is recorded in D-009; verification is recorded in D-010. Later multi-table writes still need entries.
- [x] **Search implementation:** Case-insensitive `LIKE` queries vs SQLite FTS.
- [ ] **Error handling:** Domain exception hierarchy and CLI error mapping.

## Entry Template (copy above when adding a new decision)
## D-011: Short Decision Title
- **Status:** Proposed | Accepted | Superseded by D-00X
- **Date:** YYYY-MM
- **Context:** Problem or constraint that forced this choice.
- **Decision:** Chosen approach.
- **Alternatives Considered:** Other realistic options evaluated.
- **Why This Option:** Core reason(s) it fits best right now.
- **Trade-offs / Consequences:** Limitations, risks, or follow-up care required.