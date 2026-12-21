# Engineering Knowledge Hub (DevConnect): delivery plan

Single developer with an AI coding agent. One week: 5 days at 5 hours = **25 human hours**. Java 21, Maven, SQLite (JDBC), console UI.

Sources: `Docs/Engineering_Knowledge_Hub_DevConnect (1).docx` (BRD), `Docs/Architecutre/*.png` (ER diagram, use case diagram, class diagram 1 domain model, class diagram 2 CLI and services), and the intentional changes in the planning brief (IC-1 to IC-5 below).

Tracker import file: `DevConnect_Tracker_Export.csv` (same folder).

## Contents

- Assumptions, open questions and capacity verdict
- 1. Phase overview
- 1A. Five-day delivery schedule
- 1B. Working model with the AI agent
- 2. Epics
- 3. User stories
- 4. Tasks
- 5. Definition of Done
- 6. Traceability matrix
- 7. Risks and order of attack
- 8. Tracker export

## Assumptions, open questions and capacity verdict

### Intentional changes applied (override the BRD)

| ID | Change |
|---|---|
| IC-1 | Three roles DEVELOPER, REVIEWER, ADMIN. Registration always creates DEVELOPER. REVIEWER inherits all DEVELOPER permissions. |
| IC-2 | Only ADMIN can view all users, change roles, activate/deactivate accounts, manage categories, view all articles. Q3: ADMIN is administration-only and has no developer or reviewer permissions. Q7: an ADMIN cannot change own role or deactivate own account, and the last active ADMIN cannot be demoted or deactivated. |
| IC-3 | `users.is_active`; a deactivated user cannot sign in. |
| IC-4 | REVIEWER can verify articles, add categories and view the knowledge-base summary. Q4: REVIEWER views and adds categories; ADMIN views, adds and renames; DEVELOPER cannot add or manage categories; deletion is outside the MVP. |
| IC-5 | Composite unique constraints on article_tags, article_versions, ratings, encounters (article_contributors already unique in BRD). |

### Assumptions

- A1. **Java 21 LTS and Maven 3.9.** Both are installed on this machine (OpenJDK 21, Maven 3.9.16; Gradle is not installed). Maven is recommended: single module, convention-based layout, Surefire for unit tests (`*Test`) and Failsafe for integration tests (`*IT`) with no build-script code to maintain.
- A2. **FR IDs are assigned by this plan.** The BRD lists functional requirements by module without IDs. This plan numbers them FR-01 to FR-35 (Level 1 plus intentional changes) and FR-L2-01 to FR-L2-03 (Level 2). The list is in section 6.
- A3. **Dependencies:** `org.xerial:sqlite-jdbc` and JUnit 5 only. Passwords use JDK `PBKDF2WithHmacSHA256` with a random salt, so no extra security library is needed.
- A4. **Package base** `com.devconnect` with `app`, `cli`, `domain`, `service`, `repository`, `repository.sqlite`, `infra`; in-memory repositories live in `src/test`.
- A5. **Single shared JDBC connection** for the console session. `JdbcTransactionManager` controls auto-commit on it. Create article is also transactional (multi-step write), not only edit.
- A6. **Task sizing.** Every implementation task is at most 4 hours of manual-equivalent effort (most are 1 to 2). With the agent writing the code, the human time is the review figure given per story. Git and self-review tasks are shorter than an hour; they are separate tasks because the brief requires them.
- A7. **Human hours are the constraint.** Agent execution time is listed per story but is not counted against the 25 hours. Every agent change still needs human review, a green `mvn clean verify` and a manual check.
- A8. **Git is local only.** Branches `feature/<story-id>-<slug>`, merged `--no-ff` into `main`. Nothing is pushed. The repository also has `develop` and `plan-diagram` branches; per the brief, stories merge into `main`.
- A9. **One story in progress at a time.** The agent never works on two branches that touch `schema.sql`, `AppContext`, `AbstractMenu` or `OpenArticleFlow` at once.
- A10. **Level 2 (BRD Section 12) is in scope of the BRD but gated** on Level 1 acceptance, so it sits in the future backlog as epic E13.
- A11. **Calendar day** for encounters uses the system default time zone through an injected `java.time.Clock`.
- A12. **Deactivated users' articles stay visible** with their author name; deactivation only blocks sign-in.

### Confirmed decisions

| ID | Decision (confirmed 21 Dec 2026) | Where the plan applies it |
|---|---|---|
| Q3 | ADMIN is administration-only. It cannot create, edit, rate, log encounters or verify articles. | E02-S01 (`Role`), E04-S03 (menus, `AccessPolicy.requireAuthor`), E05-S01, E08-S01, E08-S02, E09-S01, E09-S02; trace FR-33 |
| Q4 | DEVELOPER cannot add or manage categories. REVIEWER can view and add. ADMIN can view, add and rename. Deletion is outside the MVP. | E04-S03 (menus, `AccessPolicy.requireReviewerOrAdmin`), E10-S05 (list, add, rename); trace FR-15 |
| Q7 | ADMIN cannot change their own role or deactivate their own account. The last active ADMIN cannot be demoted or deactivated. | E10-S02, E10-S03 (`UserAdminService`, `countActiveAdmins`); trace FR-31, FR-32; checked in `DemoWorkflowIT` (E12-S02) |
| Q11 | An unchanged edit is refused with 'No changes to save'. No version is created. | E07-S01 |
| Q13 | A repeated demo-data load is refused with 'Demo data is already loaded'. | E11-S01 (users), E11-S02 (articles); trace FR-28 |

### Open questions (conflicts and missing details)

Each question has the default this plan uses until it is answered. Confirmed decisions are listed above and are no longer open.

| ID | Question | Found in | Default used by this plan |
|---|---|---|---|
| Q1 | The BRD has no FR IDs. Are the FR-01 to FR-35 numbers in this plan acceptable? | BRD Section 7 | Use this plan's numbering. |
| Q2 | Class diagrams 3 (services to repository interfaces) and 4 (SQLite persistence) are not in `Docs`. Only the domain model and CLI/services diagrams were found. | Docs folder | Repository names inferred from the services and the ER diagram (E03). |
| Q5 | Can ADMIN open the knowledge-base summary? IC-4 names only REVIEWER; the use case diagram links ADMIN to it too. | IC-4 vs use case diagram | Both REVIEWER and ADMIN. |
| Q6 | How is the first ADMIN created? Registration always creates DEVELOPER and only an ADMIN can change roles. | IC-1, IC-2 | Load demo data creates one ADMIN (plus reviewer and two developers). No other bootstrap is planned. |
| Q8 | `article_versions` has one `snapshot` column in the ER diagram, but BRD Module 5 lists separate title, problem, environment, root cause, steps and solution-snapshot fields. | ER diagram vs BRD Module 5 | Follow the ER diagram: one TEXT snapshot built by `ArticleSnapshotFormatter`. |
| Q9 | Version row semantics: "Version 1 is the article as first saved" and "each later version stores the text from before the edit". | BRD Section 6.5, Module 5 | No history row at creation. Editing N to N+1 inserts history row N (text of version N) with the editor, time and change note of the edit that replaced it. The version list shows history rows plus the current version. |
| Q10 | Editing solutions: BRD allows add and edit. Removing a solution, snippet or tag is not described. Does adding tags during an edit create a new version? | BRD Modules 3, 4 | Add solution, add snippet, edit solution text, add tags, all through the versioned edit path (E07-S02, backlog). No deletes. The initial delivery covers solutions and snippets at creation only. |
| Q12 | Email format and password strength rules are not specified. | BRD Module 1 | Required and unique only. No format or strength rule planned. |
| Q14 | Can ADMIN open an article from View all articles? | IC-2 | List only (read-only overview). |
| Q15 | Re-verifying an already verified article: allowed? | BRD Module 6 | Allowed; writes a new verification row. |
| Q16 | Document cross-references are wrong: Section 13 item 2 points to tables in "Section 9" (they are in Section 10); item 4 points to "Section 12" for OOP design (Section 12 is Level 2); Section 12 refers to "Section 15" checks (acceptance is Section 14). Section 3 says "two roles" (overridden by IC-1). | BRD | Treated as typos. |

### Capacity verdict

- **Full scope does not fit in one week.** Level 1 plus the admin changes needs about 28 human hours of story work plus about 2 hours of Clean Code checkpoints, against 25 available. Level 2 adds about 2.5 hours more.
- **The MUST scope fits.** 26 MUST stories (75 points) need 21.5 human hours, plus 11 checkpoints at 10 minutes (1.8 h) = **23.3 h scheduled, 1.7 h buffer**.
- **All 8 steps of the minimum demonstrable workflow fit.** Step 7 (edit) covers body edits with version history and contributors. Adding a solution or snippet during an edit is SHOULD (E07-S02), so the demo edits the article text.
- **Not delivered in the week (9 SHOULD, 1 COULD Level 1 stories, about 6.5 h):** search filters, view/add/rename categories, ratings, encounters, frequent problems, My articles, admin view all articles, add or edit solutions/snippets/tags during an edit, demo articles, knowledge-base summary. With their checkpoint that is roughly one and a quarter extra 5-hour days. **All of them are in the future backlog**, ordered in section 1A. They are not started during the five-day delivery, even if a day ends early; spare time goes to review, testing and fixing the MUST scope.
- **Level 2 (E13) is outside the initial delivery scope.** It starts only after Level 1 is accepted (BRD Section 12).
- **Traceability is kept for every BRD business rule and use case.** Backlog stories keep their acceptance criteria and FR/BR/UC links, so section 6 still maps every requirement to a story and marks which ones are delivered in the week.
- **Consequence for BRD Section 14 (Level 1 acceptance):** checks 1, 2, 4, 5, 8 and 9 pass in the week. Check 3 passes for keyword search only (tag and technology filters are E06-S02). Checks 6 (ratings) and 7 (encounters, frequent list) need E09, which also adds the rating and encounter values to the article view and search rows. Until then, opening an article and search results show no rating or encounter values, so those two BRD display details (FR-09, FR-21) are completed by E09. Article creation in the week includes at least one solution and optional snippets; adding or editing solutions, snippets and tags during a later edit is E07-S02 (backlog). Categories added by a reviewer (UC-10) are backlog (E10-S05); in the week articles use the 8 seeded categories.
- **Verification testing order:** the demo REVIEWER and ADMIN accounts come from Load demo data on Day 2. On Day 4 and Day 5 a Developer creates the article first, then a different Reviewer reviews it. `VerificationFlowIT` (E08-S02) and `DemoWorkflowIT` (E12-S02) follow this order. The database still enforces BR-07 and BR-08 through CHECK and unique constraints. The rating and encounter features are left out entirely rather than shipped without their rules.
- **Not compromised for the deadline:** layered architecture with repository interfaces, password hashing, parameterised SQL, transactional create and edit (BR-05), and every business rule of each feature that is built.

## 1. Phase overview

Build order. Hours are human hours (review, test, integration). Phase P8 is skipped in the week and its epic is backlog. E11-S01 (demo users) is pulled forward to Day 2, because a REVIEWER or ADMIN can only exist through the demo seed (Q6).

| Phase | Goal | Epics | Est. human hours (MUST / all) | When | Exit criteria (must hold before the next phase starts) |
|---|---|---|---|---|---|
| P0 Setup and foundations | Buildable, testable skeleton | E01 | 1.25 / 1.25 | Day 1 | `mvn clean verify` green; jar starts and shows the entry menu stub; ConsoleIO and exceptions merged. |
| P1 Domain model and database schema | Rules in domain classes; schema that enforces them | E02 | 2.25 / 2.25 | Day 1 | Domain unit tests green; `SchemaIT` proves 12 tables, FKs, CHECKs, composite uniques, 8 seeded categories; schema frozen. |
| P2 Persistence layer | Storage behind interfaces; transactions | E03 | 3.5 / 3.5 | Day 1, Day 2 | All repository ITs green on a temp DB; rollback IT proves BR-05 mechanics; no SQL concatenation. |
| P3 Authentication and roles | Secure sign-in and role separation | E04 | 2.25 / 2.25 | Day 2, Day 3 | Register, sign in (good, bad, deactivated), sign out work; each role sees its own menu; AccessPolicy matrix tests green; demo users can be loaded. |
| P4 Article creation and viewing | Record and read a solved problem | E05 | 2.25 / 2.5 | Day 3 | An article with solution, snippet and tags is created as v1 Unverified and opened by id; missing id handled. |
| P5 Search | Find earlier fixes | E06 | 1 / 1.75 | Day 3 | Keyword search finds the article by a word in any of the 8 fields; empty search refused. |
| P6 Editing, versioning and contributors | Improve articles without losing history | E07 | 3 / 3.75 | Day 4 | Edit creates history row and next version in one transaction; rollback IT green; contributors recorded; old version readable. |
| P7 Verification | Trust signal from a non-author reviewer | E08 | 1.25 / 1.25 | Day 4 | A Developer creates an article; a different Reviewer sees it in the queue and verifies it with a note; self-verification and blank note refused; status shown on the article; `VerificationFlowIT` green. |
| P8 Ratings, encounters and frequent problems | Usefulness and recurrence signals | E09 | 0 / 2.25 | Backlog | (Backlog) Ratings upsert, encounter once per day, frequent list ordered. |
| P9 Admin features and reports | Access control by admin; categories; summary | E10 | 1.5 / 3.25 | Day 5 | Admin lists users, changes a role, deactivates and reactivates; deactivated user cannot sign in; own role change, own deactivation and last-active-admin demotion/deactivation refused. |
| P10 Demo data, hardening and error handling | Demo-ready and robust | E11 | 1.25 / 2 | Day 2, Day 5 | No stack traces reach the user; EOF and Exit leave nothing half-written; restart IT green. |
| P11 Documentation and final demo | Documented and proven end to end | E12 | 2 / 2 | Day 5 | README followed from a fresh clone; `DemoWorkflowIT` green; manual 8-step rehearsal done twice; `v1.0-mvp` tagged. |
| P12 Level 2 (future backlog) | Level 2 aids | E13 | 0 / 2.5 | Future | (Future) BRD Section 14 Level 2 checks pass after Level 1 acceptance. |

## 1A. Five-day delivery schedule

Each day is planned at about 4.5 to 4.75 of the 5 hours; the remainder is buffer. Total scheduled: 23.3 h of 25.

### Day 1 (4.58 h planned)

| Item | Title | Human h | Agent h |
|---|---|---|---|
| E01-S01 | Maven project skeleton | 0.75 | 0.3 |
| E01-S02 | Console I/O boundary and exception hierarchy | 0.5 | 0.3 |
| E02-S01 | Domain model with invariants | 1.25 | 0.6 |
| E02-S02 | SQLite schema and database initializer | 1 | 0.5 |
| E03-S01 | Repository interfaces, transaction manager and in-memory implementations | 0.75 | 0.5 |
| CC-P0 | Clean Code checkpoint, phase P0 | 0.17 | - |
| CC-P1 | Clean Code checkpoint, phase P1 | 0.17 | - |

- **Deliverables:** Building Maven project; ConsoleIO and exceptions; domain model with unit tests; schema.sql + DatabaseInitializer; repository interfaces with in-memory implementations.
- **Human review and testing:** Review domain classes against class diagram 1; compare schema with the ER diagram; run SchemaIT.
- **Dependencies:** None. Schema frozen at end of day.
- **End-of-day completion criteria:** `mvn clean verify` green; DB file created with 12 tables and 8 categories; 5 stories merged to main.

### Day 2 (4.67 h planned)

| Item | Title | Human h | Agent h |
|---|---|---|---|
| E03-S02 | SQLite user, category and tag repositories | 0.75 | 0.5 |
| E03-S03 | SQLite article aggregate repository | 1.25 | 0.7 |
| E03-S04 | Version, contributor and verification repositories and JDBC transactions | 0.75 | 0.5 |
| E04-S01 | Register a developer account | 0.75 | 0.5 |
| E04-S02 | Sign in, sign out and session | 0.5 | 0.3 |
| E11-S01 | Load demo users | 0.5 | 0.3 |
| CC-P2 | Clean Code checkpoint, phase P2 | 0.17 | - |

- **Deliverables:** SQLite repositories (user, category, tag, article, version, contributor, verification); JdbcTransactionManager; register and sign in/out; Load demo users.
- **Human review and testing:** Grep for SQL concatenation; walk through rollback path; register and sign in manually; check users row holds only a hash.
- **Dependencies:** Day 1 schema and interfaces.
- **End-of-day completion criteria:** All repository ITs and rollback IT green; Load demo data creates the demo admin, reviewer and developers on Day 2, and they can sign in (role menus arrive on Day 3).

### Day 3 (4.75 h planned)

| Item | Title | Human h | Agent h |
|---|---|---|---|
| E04-S03 | Role-based menus and access policy | 1 | 0.6 |
| E05-S01 | Create a knowledge article | 1.5 | 0.8 |
| E05-S02 | Open an article by id | 0.75 | 0.5 |
| E06-S01 | Search by keyword | 1 | 0.7 |
| CC-P3 | Clean Code checkpoint, phase P3 | 0.17 | - |
| CC-P4 | Clean Code checkpoint, phase P4 | 0.17 | - |
| CC-P5 | Clean Code checkpoint, phase P5 | 0.17 | - |

- **Deliverables:** Role menus and AccessPolicy (ADMIN administration-only; category permissions per Q4); create article with at least one solution and optional snippets; open article; keyword search.
- **Human review and testing:** Sign in as each demo role; create an article as a developer in the console and inspect 5 tables; run searches; review search SQL.
- **Dependencies:** Day 2 repositories, auth and demo users.
- **End-of-day completion criteria:** MVP steps 1 to 3 work end to end in the console; an admin is refused developer actions; checkpoints P3 to P5 done.

### Day 4 (4.58 h planned)

| Item | Title | Human h | Agent h |
|---|---|---|---|
| E07-S01 | Edit an article with a transactional version snapshot | 2 | 1 |
| E07-S03 | Record contributors | 0.5 | 0.3 |
| E07-S04 | List and read version history | 0.5 | 0.3 |
| E08-S01 | Review queue of unverified articles | 0.5 | 0.3 |
| E08-S02 | Verify or return an article to unverified | 0.75 | 0.4 |
| CC-P6 | Clean Code checkpoint, phase P6 | 0.17 | - |
| CC-P7 | Clean Code checkpoint, phase P7 | 0.17 | - |

- **Deliverables:** Transactional edit with version snapshot; contributors; version history; review queue; verify / unverify; `VerificationFlowIT`.
- **Human review and testing:** Line-by-line review of ArticleRevisionWriter; EditTransactionIT; VerificationFlowIT; manual run: a developer creates an article, a different reviewer verifies it, self-verification refused, edit resets status.
- **Dependencies:** Day 3 create/open and demo users; Day 2 transaction manager.
- **End-of-day completion criteria:** MVP steps 4 to 7 work, with verification tested on an article a developer created; rollback IT and VerificationFlowIT green; spare time goes to fixing and re-testing, not to backlog stories.

### Day 5 (4.75 h planned)

| Item | Title | Human h | Agent h |
|---|---|---|---|
| E10-S01 | Admin views all users | 0.5 | 0.2 |
| E10-S02 | Admin changes a user's role | 0.5 | 0.2 |
| E10-S03 | Admin activates or deactivates an account | 0.5 | 0.2 |
| E11-S03 | Error handling, clean exit and restart persistence | 0.75 | 0.4 |
| E12-S01 | README and architecture notes | 0.5 | 0.3 |
| E12-S02 | End-to-end MVP acceptance and demo rehearsal | 1.5 | 0.6 |
| CC-P9 | Clean Code checkpoint, phase P9 | 0.17 | - |
| CC-P10 | Clean Code checkpoint, phase P10 | 0.17 | - |
| CC-P11 | Clean Code checkpoint, phase P11 | 0.17 | - |

- **Deliverables:** Morning: admin user list, role change, activation. Afternoon (reserved): error-handling hardening, README, DemoWorkflowIT, rehearsal, tag v1.0-mvp.
- **Human review and testing:** Promote and deactivate users manually; try own-role change, self-deactivation and last-admin deactivation; exploratory bad-input test; follow README from a fresh clone; rehearse the demo twice in the order of `DemoWorkflowIT`.
- **Dependencies:** All MUST stories merged by early afternoon.
- **End-of-day completion criteria:** MVP step 8 works; all tests green; README complete; demo rehearsed; no unmerged branches.

### Future backlog (outside the five-day delivery)

The 9 SHOULD and 1 COULD Level 1 stories, in the recommended order for the next iteration. Checkpoint CC-P8 goes with E09.

| Order | Story | Title | Priority | Human h | Depends on |
|---|---|---|---|---|---|
| 1 | E06-S02 | Filter search by technology, tag and status | SHOULD | 0.75 | E06-S01 |
| 2 | E10-S05 | View, add and rename technology categories | SHOULD | 0.75 | E04-S03, E03-S02 |
| 3 | E09-S01 | Rate an article | SHOULD | 1 | E05-S02, E06-S01 |
| 4 | E09-S02 | Log 'I encountered this' | SHOULD | 0.75 | E05-S02, E06-S01 |
| 5 | E09-S03 | Frequently encountered problems | SHOULD | 0.5 | E09-S02 |
| 6 | E10-S04 | Admin views all articles | SHOULD | 0.25 | E04-S03, E05-S02 |
| 7 | E05-S03 | List my articles | SHOULD | 0.25 | E05-S02 |
| 8 | E07-S02 | Add or edit solutions, snippets and tags during an edit | SHOULD | 0.75 | E07-S01 |
| 9 | E11-S02 | Load demo articles, ratings and encounters | SHOULD | 0.75 | E11-S01, E07-S03, E08-S02, E09-S01, E09-S02 |
| 10 | E10-S06 | Knowledge-base summary | COULD | 0.75 | E09-S03, E08-S02 |

Backlog total: 6.5 human hours. Level 2 (E13-S01 to E13-S03, 2.5 h) follows only after Level 1 acceptance.

### End-of-phase integration gate (every phase, every day)

1. `mvn clean compile` for the whole project.
2. `mvn test` (unit tests for the phase's rules).
3. `mvn verify` (integration tests `*IT` against a temp SQLite file).
4. Run the console and repeat the workflows that already worked (sign in, create, search, edit, verify, admin as they become available).
5. Merge each finished story to `main`; nothing stays on a branch overnight.

## 1B. Working model with the AI agent

- **Per story loop:** (1) human gives the agent the story ID, acceptance criteria, task list and Definition of Done; (2) agent creates the branch, writes code and tests, runs `mvn clean verify`; (3) human reviews the diff, runs the manual check task, asks for fixes; (4) human merges.
- **Agent output is not trusted until it compiles and its tests pass.** A story is not done because the agent says it is.
- **Shared files are serialised:** `schema.sql`, `AppContext`, `AbstractMenu`, `OpenArticleFlow`, `SqliteArticleRepository`, `ArticleRevisionWriter`. Only one open branch may touch them.
- **Business rules are written test-first by the agent** (the unit test task is generated before or with the code) and the human checks each acceptance criterion has a test.
- **Human time per story** is in section 3 ("Human h"); it covers diff review, the manual check, Clean Code self-review and merge.

## 2. Epics

### E01 Project setup and foundations

- **Business goal:** A building, testable Maven project with the console boundary and exception model every later story relies on.
- **Phase:** P0 Setup and foundations
- **BRD references:** BRD Section 13 items 1, 3, 13
- **Stories:** E01-S01 Maven project skeleton (must); E01-S02 Console I/O boundary and exception hierarchy (must)

### E02 Domain model and database schema

- **Business goal:** Domain classes that own the business invariants, and a SQLite schema that enforces them a second time.
- **Phase:** P1 Domain model and database schema
- **BRD references:** FR-14, FR-29, FR-34, BR-01, BR-07, BR-08, BR-09, UC-01, ER diagram, class diagram 1, IC-3, IC-5
- **Stories:** E02-S01 Domain model with invariants (must); E02-S02 SQLite schema and database initializer (must)

### E03 Persistence layer

- **Business goal:** Services reach storage only through repository interfaces, with SQLite and in-memory implementations and a transaction manager.
- **Phase:** P2 Persistence layer
- **BRD references:** FR-17, FR-26, FR-34, BR-05, BRD Section 13 item 3
- **Stories:** E03-S01 Repository interfaces, transaction manager and in-memory implementations (must); E03-S02 SQLite user, category and tag repositories (must); E03-S03 SQLite article aggregate repository (must); E03-S04 Version, contributor and verification repositories and JDBC transactions (must)

### E04 Authentication and roles

- **Business goal:** Only known, active users get in, passwords are hashed, and each role sees and can do only what it is allowed.
- **Phase:** P3 Authentication and roles
- **BRD references:** FR-01, FR-02, FR-03, FR-04, FR-05, FR-06, FR-07, BR-10, UC-01, UC-02, UC-03, UC-04, UC-05, UC-06, UC-08, IC-1, IC-3
- **Stories:** E04-S01 Register a developer account (must); E04-S02 Sign in, sign out and session (must); E04-S03 Role-based menus and access policy (must)

### E05 Article creation and viewing

- **Business goal:** A developer records a solved problem once, completely, and anyone can read it.
- **Phase:** P4 Article creation and viewing
- **BRD references:** FR-08, FR-09, FR-11, FR-12, FR-14, FR-16, BR-01, BR-02, BR-09, UC-12, UC-13, UC-14, UC-15, UC-16, UC-17, UC-18, UC-20
- **Stories:** E05-S01 Create a knowledge article (must); E05-S02 Open an article by id (must); E05-S03 List my articles (should)

### E06 Search

- **Business goal:** An engineer finds an earlier fix by keyword and narrows it by technology, tag and status.
- **Phase:** P5 Search
- **BRD references:** FR-21, FR-22, BR-11, UC-26, UC-27, UC-28, UC-29
- **Stories:** E06-S01 Search by keyword (must); E06-S02 Filter search by technology, tag and status (should)

### E07 Editing, versioning and contributors

- **Business goal:** Articles can be improved without losing earlier text, and everyone who contributed is recorded.
- **Phase:** P6 Editing, versioning and contributors
- **BRD references:** FR-10, FR-12, FR-13, FR-17, FR-18, FR-26, BR-04, BR-05, BR-06, UC-21, UC-22, UC-23, UC-24, UC-25
- **Stories:** E07-S01 Edit an article with a transactional version snapshot (must); E07-S02 Add or edit solutions, snippets and tags during an edit (should); E07-S03 Record contributors (must); E07-S04 List and read version history (must)

### E08 Verification

- **Business goal:** Readers can tell whether a non-author reviewer has checked the current text.
- **Phase:** P7 Verification
- **BRD references:** FR-19, FR-20, BR-03, UC-19, UC-30, UC-31, UC-32, UC-33, UC-34, IC-1
- **Stories:** E08-S01 Review queue of unverified articles (must); E08-S02 Verify or return an article to unverified (must)

### E09 Ratings, encounters and frequent problems

- **Business goal:** Usefulness and recurrence become visible so the team can see which fixes help and which problems keep returning.
- **Phase:** P8 Ratings, encounters and frequent problems
- **BRD references:** FR-23, FR-24, FR-25, BR-07, BR-08, BR-12, UC-20, UC-35, UC-36, UC-37, UC-38, UC-39, UC-40, UC-41
- **Stories:** E09-S01 Rate an article (should); E09-S02 Log 'I encountered this' (should); E09-S03 Frequently encountered problems (should)

### E10 Admin features and reports

- **Business goal:** An administrator controls who can sign in and with which role; reviewers and admins maintain categories and see a summary.
- **Phase:** P9 Admin features and reports
- **BRD references:** FR-15, FR-27, FR-30, FR-31, FR-32, FR-33, BR-09, UC-10, UC-11, IC-2, IC-3, IC-4
- **Stories:** E10-S01 Admin views all users (must); E10-S02 Admin changes a user's role (must); E10-S03 Admin activates or deactivates an account (must); E10-S04 Admin views all articles (should); E10-S05 View, add and rename technology categories (should); E10-S06 Knowledge-base summary (could)

### E11 Demo data, hardening and error handling

- **Business goal:** The application can be demonstrated from an empty database and survives bad input, exit and restart.
- **Phase:** P10 Demo data, hardening and error handling
- **BRD references:** FR-28, FR-29, FR-35, BR-05, BR-10, UC-07, UC-09, UC-17, UC-42
- **Stories:** E11-S01 Load demo users (must); E11-S02 Load demo articles, ratings and encounters (should); E11-S03 Error handling, clean exit and restart persistence (must)

### E12 Documentation and final demo

- **Business goal:** Anyone can build, run and test the hub from the README, and the MVP workflow is proven end to end.
- **Phase:** P11 Documentation and final demo
- **BRD references:** BRD Section 14 (Level 1 acceptance), Section 13 item 13
- **Stories:** E12-S01 README and architecture notes (must); E12-S02 End-to-end MVP acceptance and demo rehearsal (must)

### E13 Level 2 aids (future backlog)

- **Business goal:** After Level 1 is accepted: warn about duplicates, surface stale verified articles, export one article.
- **Phase:** P12 Level 2 (future backlog)
- **BRD references:** FR-L2-01, FR-L2-02, FR-L2-03, BRD Sections 12 and 14 (Level 2)
- **Stories:** E13-S01 Similar-article warning on create (could); E13-S02 Stale verified articles list (could); E13-S03 Export one article to a text file (could)

## 3. User stories

Points use 1, 2, 3, 5, 8. "Human h" is the review, test and integration effort; "Agent h" is estimated agent execution time.

### E01 Project setup and foundations

#### E01-S01 Maven project skeleton

As the developer building DevConnect, I want a Java 21 Maven project with JUnit 5, SQLite JDBC and a fixed package layout, so that every later story starts from a project that compiles and runs its tests with one command.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 2 | MUST | Day 1 | - | 0.75 | 0.3 |

**Traceability:** BRD Section 13 items 1, 13

**Acceptance criteria**

1. Given a fresh clone, when I run `mvn clean verify`, then the build succeeds and the smoke test runs.
2. Given the built jar, when I run `java -jar target/devconnect.jar`, then the entry menu stub is printed and the program exits on 'Exit'.
3. Given the repository, when I inspect it, then `.gitignore` excludes `target/` and `*.db` files and `.editorconfig` defines formatting.

- **Agent implementation:** Generate pom.xml, package skeleton, smoke test, .gitignore, .editorconfig, README build section.
- **Human review and verification:** Check plugin and dependency versions, run the build and jar locally, confirm package names.
- **Integration dependencies:** None (first story).

#### E01-S02 Console I/O boundary and exception hierarchy

As the developer building DevConnect, I want console input/output behind an interface and a small exception hierarchy, so that menus can be tested with scripted input and every error reaches the user as a clear message.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 2 | MUST | Day 1 | E01-S01 | 0.5 | 0.3 |

**Traceability:** Clean Code Ch 7, Ch 8

**Acceptance criteria**

1. Given a menu asking for a number, when the user types `abc`, then the prompt repeats with 'Please enter a number' and nothing crashes.
2. Given a menu with options 1-4, when the user enters 9, then 'Invalid option' is shown and the menu is shown again.
3. Given a test, when it uses `ScriptedConsoleIO` with queued inputs, then it can assert on the captured output without a real console.
4. Given any domain failure, when it is thrown, then it is a subclass of the unchecked `DevConnectException` carrying a user-friendly message.

- **Agent implementation:** Generate ConsoleIO, StdConsoleIO, ScriptedConsoleIO, Menu, AbstractMenu, exception classes and tests.
- **Human review and verification:** Review that the cli package holds no business rules and that messages are plain English.
- **Integration dependencies:** Used by every menu story; must merge before E04-S03.

### E02 Domain model and database schema

#### E02-S01 Domain model with invariants

As the developer building DevConnect, I want domain classes that validate themselves and expose behaviour, not setters, so that business rules live in the domain and can be unit-tested without a database or console.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 3 | MUST | Day 1 | E01-S02 | 1.25 | 0.6 |

**Traceability:** FR-12, FR-16, BR-01, BR-09, Class diagram 1, IC-1; domain part of BR-07

**Acceptance criteria**

1. Given `new Rating(article, user, 6)`, when constructed, then a `ValidationException` says the score must be 1 to 5 (same for 0).
2. Given tags ' Deadlock ' and 'deadlock', when normalised with `Tag.normalize`, then both give the same key.
3. Given an article authored by user A, when `canBeVerifiedBy(A)` is called with A as REVIEWER, then it returns false; for another REVIEWER it returns true; for a DEVELOPER it returns false.
4. Given a `Solution` with blank title or explanation, or a `CodeSnippet` with blank language or code, when constructed, then a `ValidationException` is thrown.
5. Given Role REVIEWER, when asked if it includes DEVELOPER permissions, then yes; ADMIN does not include DEVELOPER or REVIEWER permissions (Q3: ADMIN is administration-only).

- **Agent implementation:** Generate enums, entities, value objects, DTOs and unit tests from class diagram 1.
- **Human review and verification:** Review encapsulation (no public setters, defensive copies), naming, objects-vs-data-structures split.
- **Integration dependencies:** Every repository and service depends on these types; changes after Day 1 need coordination.

#### E02-S02 SQLite schema and database initializer

As the developer building DevConnect, I want the 12-table schema created on start with foreign keys, CHECK and unique constraints, so that the database refuses invalid data even if a service has a bug, and a fresh machine starts with the seeded categories.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 3 | MUST | Day 1 | E01-S01 | 1 | 0.5 |

**Traceability:** FR-14, FR-29, FR-34, FR-05, BR-09, UC-01, ER diagram, IC-3, IC-5; schema part of BR-07 and BR-08

**Acceptance criteria**

1. Given no database file, when the application starts, then `devconnect.db` is created with all 12 tables and the 8 seed categories (Java, C++, SQL, Embedded, Git, Build & Tooling, Networking, Other).
2. Given an existing database, when the application starts again, then no table or category is duplicated and data is kept.
3. Given a connection, when a row references a missing parent, then the insert fails (foreign keys enforced on every connection).
4. Given the ratings table, when a score of 6 is inserted directly, then the CHECK constraint rejects it; a role of 'GUEST' and a status of 'DONE' are rejected the same way.
5. Given an encounter for (article 1, user 2, today), when a second identical row is inserted, then the unique constraint rejects it; the same holds for article_tags, article_versions, ratings, article_contributors pairs.
6. Given category 'SQL', when 'sql' is inserted, then the unique NOCASE constraint rejects it.

- **Agent implementation:** Generate schema.sql, ConnectionProvider, DatabaseInitializer and SchemaIT.
- **Human review and verification:** Compare every table and column with the ER diagram; open the DB in a SQLite browser; confirm PRAGMA foreign_keys is ON.
- **Integration dependencies:** Schema is frozen at end of Day 1. Later changes go through one story at a time.

### E03 Persistence layer

#### E03-S01 Repository interfaces, transaction manager and in-memory implementations

As the developer building DevConnect, I want repository and transaction interfaces with in-memory implementations for tests, so that services depend only on abstractions and their rules can be unit-tested without SQLite.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 2 | MUST | Day 1 | E02-S01 | 0.75 | 0.5 |

**Traceability:** BR-05, Class diagram 2, Section 13 item 3, DIP

**Acceptance criteria**

1. Given a service class, when I read its imports, then it uses only `com.devconnect.repository` interfaces and no `java.sql` type.
2. Given `InMemoryUserRepository` holding 'Alice', when `findByUsername("ALICE")` is called, then Alice is returned.
3. Given `ImmediateTransactionManager`, when `inTransaction(work)` is called, then the work runs and its result is returned (used by unit tests).

- **Agent implementation:** Generate repository interfaces, in-memory implementations and their tests. (The transaction interface is in this story; JdbcTransactionManager itself is built in E03-S04.)
- **Human review and verification:** Review interface names and method signatures (domain types only, intention-revealing names).
- **Integration dependencies:** Interfaces are shared by all services; signature changes later must update both implementations in the same story.

#### E03-S02 SQLite user, category and tag repositories

As the developer building DevConnect, I want JDBC implementations for users, categories and tags using prepared statements only, so that authentication and article classification can persist data safely (category rename is added later in E10-S05).

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 3 | MUST | Day 2 | E03-S01, E02-S02 | 0.75 | 0.5 |

**Traceability:** FR-02, FR-16, BR-09, Clean Code Ch 8

**Acceptance criteria**

1. Given a saved user 'Alice', when `findByUsername("alice")` runs against SQLite, then Alice is returned with her role and active flag.
2. Given tag 'deadlock' exists, when `findOrCreate("deadlock")` runs, then the existing id is returned and no row is added.
3. Given any SQLException, when it occurs in a repository, then it is wrapped in `DataAccessException` without exposing SQL text to the user.
4. Given the source code, when searched for SQL built with `+` or `String.format`, then none is found.

- **Agent implementation:** Generate SqlExecutor helper, three repositories and integration tests.
- **Human review and verification:** Review row mapping, NOCASE use, exception wrapping; grep for SQL concatenation.
- **Integration dependencies:** Depends on frozen schema from E02-S02.

#### E03-S03 SQLite article aggregate repository

As the developer building DevConnect, I want to save and load an article with its solutions, snippets, tags and contributors, so that create, view and edit stories can persist the whole aggregate.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 5 | MUST | Day 2 | E03-S02 | 1.25 | 0.7 |

**Traceability:** FR-08, FR-09, BR-02

**Acceptance criteria**

1. Given an article with 2 solutions, 1 snippet and 2 tags, when inserted and loaded by id, then all parts come back equal.
2. Given an article id that does not exist, when `findById` runs, then an empty Optional is returned.
3. Given an article insert with an unknown category id, when executed, then the foreign key rejects it and nothing is kept (caller runs it inside a transaction).

- **Agent implementation:** Generate SqliteArticleRepository and round-trip integration tests.
- **Human review and verification:** Review aggregate mapping, query count per load, update statement columns.
- **Integration dependencies:** Used by E05, E07, E08. Owns `SqliteArticleRepository`; later stories add methods here one at a time.

#### E03-S04 Version, contributor and verification repositories and JDBC transactions

As the developer building DevConnect, I want repositories for history, contributors and verifications plus a JDBC transaction manager, so that multi-step writes commit or roll back together (BR-05).

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 3 | MUST | Day 2 | E03-S02 | 0.75 | 0.5 |

**Traceability:** FR-17, FR-26, BR-05, BR-06

**Acceptance criteria**

1. Given `JdbcTransactionManager`, when work inserts two rows and then throws, then neither row is in the database.
2. Given a nested `inTransaction` call, when it runs inside an outer one, then it joins the outer transaction instead of committing early.
3. Given `ArticleVersionRepository`, when I inspect it, then it has insert and read methods only (history rows are immutable).
4. Given contributor (article 1, user 2) exists, when `addIfAbsent(1, 2)` runs, then no second row is created.

- **Agent implementation:** Generate JdbcTransactionManager, three repositories and rollback integration test.
- **Human review and verification:** Walk through commit/rollback/autoCommit restore paths line by line.
- **Integration dependencies:** Risk-reduction story for E07-S01 (transactional edit).

### E04 Authentication and roles

#### E04-S01 Register a developer account

As a new engineer, I want to register with my name, username, email and password, so that I can sign in and use the hub.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 3 | MUST | Day 2 | E03-S02 | 0.75 | 0.5 |

**Traceability:** FR-01, FR-02, FR-03, BR-10, UC-02, UC-03, IC-1

**Acceptance criteria**

1. Given valid details, when I register, then the account is saved with role DEVELOPER, `is_active = 1`, and only a password hash is stored.
2. Given user 'alice' exists, when I register 'ALICE', then registration is refused with 'Username already taken' and I stay on the entry menu.
3. Given email 'a@x.com' exists, when I register 'A@X.com', then registration is refused with 'Email already registered'.
4. Given an empty full name, username, email or password, when I submit, then registration is refused naming the missing field and nothing is saved.
5. Given any registration, when it completes, then the plain password never appears in the database, console output or logs.

- **Agent implementation:** Generate PasswordHasher, Pbkdf2PasswordHasher, AuthService.register, Register flow and tests.
- **Human review and verification:** Verify hashing parameters, check the users row in SQLite, confirm no password echo.
- **Integration dependencies:** Needs SqliteUserRepository (E03-S02).

#### E04-S02 Sign in, sign out and session

As a registered user, I want to sign in and sign out, so that the hub knows who I am and what my role allows for the whole session.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 2 | MUST | Day 2 | E04-S01 | 0.5 | 0.3 |

**Traceability:** FR-04, FR-05, FR-06, UC-04, UC-05, UC-06, UC-08, IC-3

**Acceptance criteria**

1. Given valid credentials of an active user, when I sign in, then the session holds my user and role and the main menu for my role is shown.
2. Given an unknown username or a wrong password, when I sign in, then I see 'Invalid username or password' (same message for both) and stay on the entry menu.
3. Given a deactivated user with the correct password, when they sign in, then sign-in is refused with 'This account is deactivated. Contact an administrator.'
4. Given a signed-in user, when they choose Sign out, then the session is cleared and the entry menu is shown.

- **Agent implementation:** Generate SessionContext, AuthService.login/logout, menu wiring and tests.
- **Human review and verification:** Manual sign-in with good, bad and deactivated accounts.
- **Integration dependencies:** E10-S03 relies on the deactivated check here.

#### E04-S03 Role-based menus and access policy

As a signed-in user, I want a main menu that matches my role, so that I see only the actions I am allowed to perform, and the services refuse anything else.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 3 | MUST | Day 3 | E04-S02, E01-S02, E11-S01 | 1 | 0.6 |

**Traceability:** FR-07, FR-33, UC-01, UC-04, UC-05, IC-1, Q3, Q4, use case diagram

**Acceptance criteria**

1. Given a DEVELOPER, when signed in, then the menu shows Search, Create article, Open article by id, Frequently encountered problems, My articles, Sign out, Exit (only implemented items are listed), and no category option.
2. Given a REVIEWER, when signed in, then the menu shows the developer items plus Review unverified articles, Categories (view and add), Knowledge base summary.
3. Given an ADMIN, when signed in, then the menu shows View all users, Change user role, Activate/deactivate user, View all articles, Manage categories (view, add, rename), Knowledge base summary, Sign out, Exit, and none of Create article, Edit, Rate, Log encounter, Review queue or Verify.
4. Given a DEVELOPER, when a reviewer-only or admin-only service method is called directly, then `AuthorizationException` is thrown (rules enforced in services, not only hidden in menus).
5. Given a REVIEWER, when `AccessPolicy.requireAdmin` is called, then `AuthorizationException` is thrown; given an ADMIN, when `requireAuthor` or `requireReviewer` is called, then `AuthorizationException` is thrown (Q3).
6. Given the entry menu, when the app starts, then Sign in, Register, Load demo data and Exit are shown.
7. Given a backlog menu option whose story is not yet delivered (Categories, Manage categories, and the backlog items above), when the menu is shown, then that option is absent; E10-S05 adds the category options.

- **Agent implementation:** Generate AccessPolicy, menus, MainMenuFactory, ConsoleApp loop, composition root and tests.
- **Human review and verification:** Sign in as each demo role and compare menus with BRD Section 5, the use case diagram and the category decision.
- **Integration dependencies:** Composition root `AppContext` is edited by many later stories: only one branch edits it at a time.

### E05 Article creation and viewing

#### E05-S01 Create a knowledge article

As a developer, I want to record a solved problem with its category, tags, at least one solution and optional code snippets, so that the next person who hits it can find the whole story.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 5 | MUST | Day 3 | E03-S03, E03-S04, E04-S03 | 1.5 | 0.8 |

**Traceability:** FR-08, FR-12, FR-14, FR-16, BR-01, BR-02, BR-09, BR-10, UC-12, UC-13, UC-14

**Acceptance criteria**

1. Given all required fields and at least one solution, when I save, then the article is stored as version 1, UNVERIFIED, with me as author, and its id is printed.
2. Given a solution and no code snippets, when I save, then the article is saved (snippets are optional at creation).
3. Given a solution with two snippets that each have a language and code, when I save, then both snippets are stored under that solution.
4. Given a missing title, category, problem description, troubleshooting steps or solution, when I save, then the save is refused naming the missing item and no row is written in any table.
5. Given a solution without title or explanation, or a snippet without language or code, when I save, then the save is refused.
6. Given tag 'deadlock' exists, when I enter ' Deadlock ', then the article links to the existing tag and its spelling stays 'deadlock'.
7. Given an ADMIN, when they call `createArticle`, then `AuthorizationException` is thrown (Q3).
8. Given a failure while inserting snippets, when the save runs, then the article, solutions and tags are rolled back together.

- **Agent implementation:** Generate ArticleValidator, ArticleService.createArticle, CreateArticleFlow and tests.
- **Human review and verification:** Create an article through the console; inspect rows in articles, solutions, code_snippets, tags, article_tags.
- **Integration dependencies:** First story that edits AppContext for articles; E06 and E07 build on it.

#### E05-S02 Open an article by id

As a developer, I want to open an article by its id and see everything about it, so that I can judge and apply the fix.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 3 | MUST | Day 3 | E05-S01 | 0.75 | 0.5 |

**Traceability:** FR-09, UC-16, UC-17, UC-18

**Acceptance criteria**

1. Given an existing id, when I open it, then I see title, technology, tags, problem, environment, root cause, steps, solutions with snippets, author, contributors, verification status (and reviewer, time, note when present) and the version list. Rating and encounter values are not shown yet; E09-S01 and E09-S02 add them.
2. Given an id that does not exist, when I open it, then 'Article 999 was not found' is shown and I return to the menu.
3. Given an UNVERIFIED article, when I read it, then its status is still UNVERIFIED afterwards.
4. Given a non-number id, when entered, then I am asked again.

- **Agent implementation:** Generate ArticleDetails read model, service method, ArticleView renderer, OpenArticleFlow and tests.
- **Human review and verification:** Open several articles; check layout readability and messages.
- **Integration dependencies:** OpenArticleFlow action submenu is extended by E07, E08, E09 (one branch at a time).

#### E05-S03 List my articles

As a developer, I want to list the articles I authored, so that I can return to my own write-ups quickly.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 1 | SHOULD | Future backlog (order 7) | E05-S02 | 0.25 | 0.2 |

**Traceability:** FR-11, UC-15

**Acceptance criteria**

1. Given I authored 2 articles and another user authored 1, when I choose My articles, then exactly my 2 are listed with id, title, technology, status, version.
2. Given I authored none, when I choose My articles, then 'You have not written any articles yet' is shown.
3. Given I am a contributor (not author) to an article, when I list My articles, then it is not included.

- **Agent implementation:** Generate listByAuthor service method, flow and tests.
- **Human review and verification:** Quick manual check.
- **Integration dependencies:** Adds one option to DeveloperMenu.

### E06 Search

#### E06-S01 Search by keyword

As a developer, I want to search by keyword across articles, solutions and tags, so that I find an earlier fix before I start debugging.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 5 | MUST | Day 3 | E05-S01 | 1 | 0.7 |

**Traceability:** FR-21, BR-11, UC-26, UC-29, Rating and encounter columns of the BRD result row are delivered by E09

**Acceptance criteria**

1. Given an article whose snippet explanation contains 'PopLocalFrame', when I search 'poplocalframe', then the article is returned (case ignored); the same holds for title, problem, environment, root cause, steps, solution text and tag name.
2. Given a keyword found in two solutions of one article, when I search, then that article appears once.
3. Given results, when shown, then each row has id, title, technology and status. Rating and encounter columns are not shown yet; E09 adds them.
4. Given an empty keyword and no filter, when I search, then 'Enter a keyword or choose a filter' is shown and nothing is queried (BR-11).
5. Given the keyword '100%', when I search, then '%' is matched literally, not as a wildcard.
6. Given no match, when I search, then 'No articles found' is shown.

- **Agent implementation:** Generate SearchService, SqliteSearchRepository query, LikePattern helper, SearchFlow, unit and integration tests.
- **Human review and verification:** Review the SQL (joins, DISTINCT, parameters), run manual searches.
- **Integration dependencies:** Search SQL is extended by E06-S02; keep the query builder in one class.

#### E06-S02 Filter search by technology, tag and status

As a developer, I want to narrow search results by technology, tag and verification status, so that I see only the relevant, trusted results.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 3 | SHOULD | Future backlog (order 1) | E06-S01 | 0.75 | 0.4 |

**Traceability:** FR-22, BR-11, UC-27, UC-28

**Acceptance criteria**

1. Given an empty keyword and technology 'Embedded', when I search, then only Embedded articles are returned.
2. Given an empty keyword and tag ' CMake ', when I search, then articles tagged 'cmake' are returned (tag normalised).
3. Given keyword 'deadlock', technology SQL, tag 'batch' and status Verified, when I search, then only articles matching all four are returned.
4. Given status 'any', when combined with a keyword, then both verified and unverified articles are returned.

- **Agent implementation:** Extend query builder, flow prompts, tests.
- **Human review and verification:** Review WHERE clause building and run combined searches.
- **Integration dependencies:** Edits SqliteSearchRepository and SearchFlow from E06-S01.

### E07 Editing, versioning and contributors

#### E07-S01 Edit an article with a transactional version snapshot

As a developer, I want to edit an article's text with a change note, so that the article improves while the earlier text stays readable.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 8 | MUST | Day 4 | E05-S02, E03-S04 | 2 | 1 |

**Traceability:** FR-10, FR-13, FR-17, BR-04, BR-05, BR-06, UC-21, UC-22, Q11 (no-change refusal)

**Acceptance criteria**

1. Given article version 2, when I save an edit with a note, then a history row with version_number 2 holds the previous text and the article becomes version 3.
2. Given a VERIFIED article, when any edit is saved, then its status becomes UNVERIFIED and the previous version remains readable.
3. Given a blank change note, when I save, then the edit is refused and nothing changes.
4. Given no field was changed, when I save, then 'No changes to save' is shown and no version is created (Q11).
5. Given the version insert fails (e.g. a duplicate version row exists), when I save, then the article row, contributors and history are all unchanged (BR-05).
6. Given any edit, when saved, then author_id is unchanged.

- **Agent implementation:** Generate ArticleSnapshotFormatter, ArticleRevisionWriter, ArticleService.editArticle, EditArticleFlow, unit and rollback tests.
- **Human review and verification:** Review transaction boundary line by line; edit a verified article in the console and inspect the DB.
- **Integration dependencies:** Highest-risk story. Start Day 4 with it. ArticleRevisionWriter is reused by E07-S02 and E07-S03.

#### E07-S02 Add or edit solutions, snippets and tags during an edit

As a developer, I want to add a solution or snippet, correct a solution's text, or add tags on an existing article, so that better fixes can be added to the same article without losing the earlier ones (SHOULD: the initial delivery covers solutions and snippets only at creation, E05-S01).

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 3 | SHOULD | Future backlog (order 8) | E07-S01 | 0.75 | 0.5 |

**Traceability:** FR-12, FR-13, FR-16, BR-04, BR-05, BR-06, UC-21, UC-24

**Acceptance criteria**

1. Given an article, when I add a solution with title and explanation and a change note, then the version increases by one, status becomes UNVERIFIED and the snapshot holds the previous solution set.
2. Given a solution, when I add a snippet with language and code, then the same version and verification rules apply.
3. Given a new solution without explanation, when I save, then it is refused and nothing changes.
4. Given I am not the author, when I add a solution, then I am added to contributors once.

- **Agent implementation:** Extend service and edit flow; tests.
- **Human review and verification:** Manual add-solution run; check snapshot text.
- **Integration dependencies:** Reuses ArticleRevisionWriter; edits EditArticleFlow.

#### E07-S03 Record contributors

As a reader, I want to see the original author and everyone who later edited the article, so that I know whom to ask.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 2 | MUST | Day 4 | E07-S01 | 0.5 | 0.3 |

**Traceability:** FR-26, BR-06, BR-05, UC-24, UC-25

**Acceptance criteria**

1. Given Bob edits Alice's article twice, when I open it, then Alice is the author and Bob is listed once as a contributor.
2. Given Alice edits her own article, when saved, then Alice is not added to contributors.
3. Given the contributor insert fails, when the edit is saved, then the whole edit rolls back (same transaction).

- **Agent implementation:** Add contributor step to ArticleRevisionWriter; render contributors; tests.
- **Human review and verification:** Two-user manual check.
- **Integration dependencies:** Edits ArticleRevisionWriter right after E07-S01 merges.

#### E07-S04 List and read version history

As a developer, I want to list an article's versions and open an earlier one, so that I can see how the fix changed and recover earlier steps.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 2 | MUST | Day 4 | E07-S01 | 0.5 | 0.3 |

**Traceability:** FR-18, FR-17, UC-23

**Acceptance criteria**

1. Given an article at version 3, when I list versions, then I see versions 1, 2 (history: editor, saved at, change note) and 3 (current), with no gaps.
2. Given version 1, when I open it, then the original title, body and solutions are shown exactly as first saved.
3. Given version 7 does not exist, when I open it, then 'Version 7 was not found' is shown.
4. Given the version screen, when I look for edit options, then none exist (history is read-only).

- **Agent implementation:** Generate listVersions/getVersion, VersionHistoryFlow and tests.
- **Human review and verification:** After two edits, compare v1 with the original.
- **Integration dependencies:** Adds Versions to OpenArticleFlow.

### E08 Verification

#### E08-S01 Review queue of unverified articles

As a reviewer, I want a queue of unverified articles, so that I know what needs checking.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 2 | MUST | Day 4 | E05-S02, E04-S03 | 0.5 | 0.3 |

**Traceability:** FR-19, UC-30, IC-1, Q3

**Acceptance criteria**

1. Given a DEVELOPER created 2 articles and a REVIEWER created and verified 1, when the reviewer opens the queue, then the 2 developer articles are listed with id, title, technology, author, version and last updated time.
2. Given every article is verified, when I open the queue, then 'No articles are waiting for review' is shown.
3. Given a DEVELOPER or ADMIN, when the queue service is called, then `AuthorizationException` is thrown.

- **Agent implementation:** Generate VerificationService.getUnverifiedQueue, ReviewQueueFlow and tests.
- **Human review and verification:** Manual queue check as reviewer, using articles a developer created.
- **Integration dependencies:** Adds option to ReviewerMenu. Test data is created by signing in as a Developer first; demo articles are not loaded in the initial delivery.

#### E08-S02 Verify or return an article to unverified

As a reviewer, I want to mark someone else's article Verified, or return it to Unverified, with a note, so that readers know whether the current text has been checked.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 3 | MUST | Day 4 | E08-S01 | 0.75 | 0.4 |

**Traceability:** FR-20, BR-03, UC-19, UC-31, UC-32, UC-33, UC-34

**Acceptance criteria**

1. Given an article authored by Alice, when reviewer Rita sets Verified with note 'Checked on 3.2', then a verification row (Rita, time, note, VERIFIED) is stored and the article status is VERIFIED.
2. Given a verified article Rita did not author, when she sets Unverified with a note, then status becomes UNVERIFIED and the note is kept.
3. Given an article authored by Rita, when Rita tries to change its status, then it is refused with 'You cannot verify your own article' and nothing changes.
4. Given an empty note, when a status change is submitted, then it is refused with 'A note is required'.
5. Given a DEVELOPER, when calling `setStatus`, then `AuthorizationException` is thrown.
6. Given an ADMIN, when calling `setStatus` or the review queue, then `AuthorizationException` is thrown (Q3).
7. Given a verified article, when anyone opens it, then status, reviewer name, time and note are shown.

- **Agent implementation:** Generate VerificationService.setStatus, VerifyArticleFlow, view changes and tests.
- **Human review and verification:** Run MVP demo steps 4-6 manually, in the same order as VerificationFlowIT.
- **Integration dependencies:** Uses TransactionManager; edits ArticleView and ReviewerMenu. Verification testing always starts from an article created by a Developer.

### E09 Ratings, encounters and frequent problems

#### E09-S01 Rate an article

As a developer, I want to rate someone else's article from 1 to 5 and change my rating later, so that readers see which write-ups actually help.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 3 | SHOULD | Future backlog (order 3) | E05-S02, E06-S01 | 1 | 0.5 |

**Traceability:** FR-23, FR-09, FR-21, BR-07, UC-20, UC-35, UC-36, UC-37, UC-38, Q3

**Acceptance criteria**

1. Given Bob opens Alice's article, when he rates 4, then one rating is stored and the article shows '4.0 (1 rating)'.
2. Given Bob rated 4, when he rates 2, then his row is updated (still one row) and the average is recalculated.
3. Given Alice opens her own article, when she rates it, then 'You cannot rate your own article' is shown.
4. Given a score of 0, 6 or 'abc', when submitted, then it is refused with 'Score must be a whole number from 1 to 5'.
5. Given ratings 4 and 5, when shown, then the average is '4.5'.
6. Given an article with no ratings, when I open it or see it in search results, then the article view says 'No ratings yet' and the result row shows a blank average, never '0.0' (UC-20).
7. Given an ADMIN, when `rate` is called, then `AuthorizationException` is thrown (Q3).

- **Agent implementation:** Generate RatingService, SqliteRatingRepository.saveOrUpdate, RatingSummary, flow, display updates, tests.
- **Human review and verification:** Manual rating run; review upsert SQL.
- **Integration dependencies:** Adds Rate action to OpenArticleFlow and the rating columns to ArticleView and search results (deferred from E05-S02 and E06-S01).

#### E09-S02 Log 'I encountered this'

As a developer, I want to log that I hit a documented problem, so that recurring problems become visible.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 2 | SHOULD | Future backlog (order 4) | E05-S02, E06-S01 | 0.75 | 0.4 |

**Traceability:** FR-24, FR-09, FR-21, BR-08, UC-39, UC-40, Q3

**Acceptance criteria**

1. Given I open an article, when I choose 'I encountered this', then an encounter for today is stored and the count rises by one.
2. Given I already logged it today, when I log again, then 'Already logged today' is shown and the count is unchanged.
3. Given I logged it yesterday, when I log today, then the count rises by one.
4. Given I am the author, when I log an encounter, then it is accepted.
5. Given an article with encounters, when I open it or see it in search results, then the encounter count is shown.
6. Given an ADMIN, when `logEncounter` is called, then `AuthorizationException` is thrown (Q3).

- **Agent implementation:** Generate EncounterService.logEncounter with Clock, SqliteEncounterRepository.addIfAbsent, action, tests.
- **Human review and verification:** Manual double-log run; check date handling.
- **Integration dependencies:** Adds action to OpenArticleFlow.

#### E09-S03 Frequently encountered problems

As a developer, I want a ranked list of articles by encounter count, optionally for one technology, so that the team can see which failures deserve a permanent fix.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 2 | SHOULD | Future backlog (order 5) | E09-S02 | 0.5 | 0.3 |

**Traceability:** FR-25, BR-12, UC-41

**Acceptance criteria**

1. Given articles with 3, 1 and 0 encounters, when I open the list, then the first two appear in order 3, 1 and the third is absent.
2. Given two articles with the same count, when listed, then they are ordered by title.
3. Given technology filter SQL, when applied, then only SQL articles appear.
4. Given each row, when shown, then it has title, technology, encounter count, average rating and status.

- **Agent implementation:** Generate query, service method, flow and tests.
- **Human review and verification:** Manual check with demo data.
- **Integration dependencies:** Adds option to DeveloperMenu.

### E10 Admin features and reports

#### E10-S01 Admin views all users

As an admin, I want to list all users with role and status, so that I can manage access.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 1 | MUST | Day 5 | E04-S03 | 0.5 | 0.2 |

**Traceability:** FR-30, IC-2

**Acceptance criteria**

1. Given 4 users, when I choose View all users, then all 4 are listed with id, full name, username, email, role and Active/Deactivated (never the password hash).
2. Given a REVIEWER or DEVELOPER, when `listUsers` is called, then `AuthorizationException` is thrown.

- **Agent implementation:** Generate UserAdminService.listUsers, flow, tests.
- **Human review and verification:** Manual list check.
- **Integration dependencies:** Adds option to AdminMenu.

#### E10-S02 Admin changes a user's role

As an admin, I want to change a user's role between DEVELOPER, REVIEWER and ADMIN, so that the right people can review or administer.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 2 | MUST | Day 5 | E10-S01 | 0.5 | 0.2 |

**Traceability:** FR-31, IC-2, Q7

**Acceptance criteria**

1. Given developer Bob, when I set his role to REVIEWER, then his next sign-in shows the reviewer menu.
2. Given reviewer Rita, when I set her role to DEVELOPER, then she can no longer open the review queue.
3. Given an unknown user id, when I change a role, then 'User 99 was not found' is shown.
4. Given a non-admin, when `changeRole` is called, then `AuthorizationException` is thrown.
5. Given I am the signed-in admin, when I try to change my own role, then it is refused with 'You cannot change your own role' (Q7).
6. Given admin Ann is the only active ADMIN, when any admin tries to change Ann's role to REVIEWER or DEVELOPER, then it is refused with 'The last active administrator cannot be demoted' (Q7).
7. Given two active ADMINs, when one demotes the other to DEVELOPER, then the change succeeds.

- **Agent implementation:** Generate changeRole, last-active-admin check, flow, tests.
- **Human review and verification:** Promote a developer and sign in as them; try own-role change and last-admin demotion.
- **Integration dependencies:** Uses SqliteUserRepository.updateRole. Last-active-admin check shared with E10-S03 in one private method.

#### E10-S03 Admin activates or deactivates an account

As an admin, I want to deactivate and reactivate user accounts, so that people who should no longer have access cannot sign in, without deleting their articles.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 2 | MUST | Day 5 | E10-S01, E04-S02 | 0.5 | 0.2 |

**Traceability:** FR-32, FR-05, IC-2, IC-3, Q7

**Acceptance criteria**

1. Given active developer Bob, when I deactivate him, then his sign-in is refused with the deactivated message and his articles are still visible with his name.
2. Given deactivated Bob, when I activate him, then he can sign in again.
3. Given a non-admin, when `setActive` is called, then `AuthorizationException` is thrown.
4. Given I am the signed-in admin, when I try to deactivate myself, then it is refused with 'You cannot deactivate your own account' (Q7).
5. Given admin Ann is the only active ADMIN, when any admin tries to deactivate Ann, then it is refused with 'The last active administrator cannot be deactivated' (Q7).
6. Given two active ADMINs, when one deactivates the other, then the change succeeds and the deactivated admin cannot sign in.

- **Agent implementation:** Generate setActive, flow, tests; reuse the last-active-admin check from E10-S02.
- **Human review and verification:** Deactivate a user, try their sign-in, reactivate; try self-deactivation.
- **Integration dependencies:** Relies on the login check from E04-S02 and the last-active-admin check from E10-S02.

#### E10-S04 Admin views all articles

As an admin, I want to list every article with status and author, so that I have an overview of the knowledge base content.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 1 | SHOULD | Future backlog (order 6) | E04-S03, E05-S02 | 0.25 | 0.2 |

**Traceability:** FR-33, IC-2

**Acceptance criteria**

1. Given 5 articles in mixed status, when I choose View all articles, then all 5 are listed with id, title, technology, status, author and version.
2. Given a non-admin, when `listAll` is called, then `AuthorizationException` is thrown.

- **Agent implementation:** Generate listAll, flow, tests.
- **Human review and verification:** Manual check.
- **Integration dependencies:** Adds option to AdminMenu.

#### E10-S05 View, add and rename technology categories

As a reviewer or admin, I want to view and add categories, and as an admin to rename them, so that articles on a new stack can be classified and category names stay correct (Q4).

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 3 | SHOULD | Future backlog (order 2) | E04-S03, E03-S02 | 0.75 | 0.4 |

**Traceability:** FR-15, BR-09, UC-10, IC-2, IC-4, Q4

**Acceptance criteria**

1. Given a REVIEWER or ADMIN, when I open Categories, then all categories are listed alphabetically.
2. Given 'Rust' does not exist, when a REVIEWER or ADMIN adds ' Rust ', then category 'Rust' is saved and appears in the create-article list.
3. Given 'SQL' exists, when I add 'sql', then it is refused with 'Category already exists' and 'SQL' keeps its spelling.
4. Given a blank name, when I add or rename, then it is refused.
5. Given an ADMIN, when I rename 'Build & Tooling' to 'Build and Tooling', then existing articles show the new name and the old name no longer appears.
6. Given an ADMIN, when I rename 'SQL' to 'java', then it is refused with 'Category already exists'; when I rename 'SQL' to 'Sql', then only the spelling changes.
7. Given a REVIEWER, when `renameCategory` is called, then `AuthorizationException` is thrown.
8. Given a DEVELOPER, when `listCategories` for management, `addCategory` or `renameCategory` is called, then `AuthorizationException` is thrown.
9. Given any role, when I look at the category menus, then there is no delete option (deletion is outside the MVP).

- **Agent implementation:** Generate CategoryService (list, add, rename), repository rename, flows, tests.
- **Human review and verification:** Add a category as reviewer, rename it as admin, use it in a new article.
- **Integration dependencies:** Adds Categories to ReviewerMenu and Manage categories to AdminMenu. AccessPolicy.requireReviewerOrAdmin comes from E04-S03.

#### E10-S06 Knowledge-base summary

As a reviewer or admin, I want a short summary of the knowledge base, so that I can see coverage, verification backlog and hotspots at a glance.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 3 | COULD | Future backlog (order 10) | E09-S03, E08-S02 | 0.75 | 0.4 |

**Traceability:** FR-27, UC-11, IC-4

**Acceptance criteria**

1. Given seeded data, when I open the summary, then I see total articles, verified count, unverified count, count per technology and the top five articles by encounter count.
2. Given an empty database, when I open the summary, then zeros are shown and the top-five list says 'No encounters logged'.
3. Given a DEVELOPER, when `knowledgeBaseSummary` is called, then `AuthorizationException` is thrown.

- **Agent implementation:** Generate ReportService, SqliteReportRepository, SummaryFlow, tests.
- **Human review and verification:** Compare numbers with demo data.
- **Integration dependencies:** Adds option to ReviewerMenu and AdminMenu.

### E11 Demo data, hardening and error handling

#### E11-S01 Load demo users

As a presenter, I want Load demo data to create an admin, a reviewer and two developers, so that the role-based workflow can be demonstrated on an empty database.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 2 | MUST | Day 2 | E04-S01 | 0.5 | 0.3 |

**Traceability:** FR-28, BR-10, UC-07, IC-1 (first ADMIN, see Q6)

**Acceptance criteria**

1. Given an empty users table, when I choose Load demo data, then users admin (ADMIN), rita (REVIEWER), alice and bob (DEVELOPER) are created with hashed passwords documented in the README.
2. Given demo users already exist, when I choose Load demo data again, then 'Demo data is already loaded' is shown and nothing is duplicated (Q13).
3. Given the load fails half-way, when it runs, then no demo user is kept (one transaction).

- **Agent implementation:** Generate DemoDataService (users part), entry-menu option, tests.
- **Human review and verification:** Document credentials in README; sign in as each user.
- **Integration dependencies:** Pulled forward to Day 2 so later stories can sign in as reviewer and admin.

#### E11-S02 Load demo articles, ratings and encounters

As a presenter, I want demo data to include fictional articles with solutions, snippets, verification, ratings and encounters, so that search, verification and frequent-problem views are populated immediately.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 3 | SHOULD | Future backlog (order 9) | E11-S01, E07-S03, E08-S02, E09-S01, E09-S02 | 0.75 | 0.5 |

**Traceability:** FR-28, BR-10, UC-07

**Acceptance criteria**

1. Given Load demo data, when it completes, then the 4 BRD sample articles exist (SQL deadlock verified with several encounters; C++ link order unverified with a snippet and one contributor; Java JNI verified and rated; Git detached HEAD for tag search).
2. Given loaded data, when I open Frequently encountered problems, then the list is not empty; encounter dates are relative to the load date.
3. Given the demo text, when scanned, then it contains no passwords, tokens, keys or company data.
4. Given demo data is loaded, when I choose Load demo data again, then 'Demo data is already loaded' is shown and no article, rating or encounter is duplicated (Q13).

- **Agent implementation:** Generate DemoArticles fixture and loader using real services; tests.
- **Human review and verification:** Read every fixture text for secrets or real data.
- **Integration dependencies:** Depends on rating and encounter stories; uses services so versions and contributors are real.

#### E11-S03 Error handling, clean exit and restart persistence

As a user, I want clear messages on any error, a clean exit and my data still there after a restart, so that the hub is trustworthy and never leaves half-written records.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 3 | MUST | Day 5 | E04-S03, E05-S01 | 0.75 | 0.4 |

**Traceability:** FR-29, FR-35, BR-05, BR-10, UC-09, UC-17, UC-42, Clean Code Ch 7

**Acceptance criteria**

1. Given any `DevConnectException`, when it reaches the menu loop, then its message is shown and the menu continues; no stack trace is printed.
2. Given an unexpected exception, when it reaches `ConsoleApp`, then 'Something went wrong. Your last action was not saved.' is shown and the app keeps running.
3. Given I am halfway through Create article, when I choose Exit or input ends (EOF), then nothing is saved and the app closes cleanly.
4. Given I created a user and an article, when I exit and start again, then both are still there.
5. Given console output and any log, when inspected, then no password or SQL text appears.

- **Agent implementation:** Generate top-level handler, EOF handling, shutdown hook, RestartPersistenceIT.
- **Human review and verification:** 20-minute exploratory test with bad inputs.
- **Integration dependencies:** Touches ConsoleApp and AbstractMenu: run after all MUST feature stories are merged.

### E12 Documentation and final demo

#### E12-S01 README and architecture notes

As a reviewer of this project, I want a README that explains how to build, run, test and demo the hub, so that I can evaluate it without asking the author.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 1 | MUST | Day 5 | E11-S03 | 0.5 | 0.3 |

**Traceability:** BRD Section 13 item 13

**Acceptance criteria**

1. Given a clean clone and JDK 21 + Maven, when I follow the README, then I can build, run the tests and start the app.
2. Given the README, when I read it, then it lists demo accounts, the menu per role, the layer structure, where each business rule BR-01 to BR-12 is enforced, and the backlog of unfinished stories.

- **Agent implementation:** Draft README sections from the code.
- **Human review and verification:** Follow the README from a fresh clone; correct anything wrong.
- **Integration dependencies:** Written after features are merged so it matches the code.

#### E12-S02 End-to-end MVP acceptance and demo rehearsal

As the project owner, I want the 8-step MVP workflow proven automatically and rehearsed manually, so that the demo works first time and regressions are caught.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 3 | MUST | Day 5 | E12-S01, E10-S03, E08-S02, E07-S04, E11-S01 | 1.5 | 0.6 |

**Traceability:** FR-29, UC-42, UC-07, BRD Section 14 (subset), Q3, Q7

**Acceptance criteria**

1. Given a fresh database, when `DemoWorkflowIT` runs, then it first loads the demo users and then the 8 MVP steps pass in order: (1) register and sign in a developer; (2) the developer creates an article with at least one solution and a snippet; (3) search for and open it; (4) the demo REVIEWER (rita) signs in, is refused when verifying her own article, and verifies the developer's article with a note; (5) a second developer signs in and sees Verified; (6) the article is edited and version 1 is still readable; (7) the demo ADMIN changes a role and deactivates and reactivates a user; (8) the last active admin cannot be deactivated.
2. Given the verification step, when it runs, then the article being reviewed was created by a Developer in an earlier step, not by the reviewer and not by demo data.
3. Given `mvn clean verify`, when run, then all unit and integration tests pass.
4. Given the manual rehearsal, when repeated after a restart, then the data is still there (UC-42).

- **Agent implementation:** Generate DemoWorkflowIT with ScriptedConsoleIO; fix defects found.
- **Human review and verification:** Manual rehearsal twice; triage and verify fixes.
- **Integration dependencies:** Final integration point; no feature work after this starts. Reuses the developer-creates, reviewer-verifies sequence from VerificationFlowIT (E08-S02).

### E13 Level 2 aids (future backlog)

#### E13-S01 Similar-article warning on create

As a developer, I want to be warned when my new article looks like an existing one, so that duplicate articles are avoided without blocking me.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 3 | COULD | Level 2 (after Level 1 acceptance) | E12-S02 | 1 | 0.5 |

**Traceability:** FR-L2-01, BRD Section 12.1

**Acceptance criteria**

1. Given existing title 'Nightly batch deadlock on two table locks', when I create 'Deadlock in nightly batch job', then that article is shown (id, title, technology, status) before I confirm.
2. Given the warning, when I confirm, then my article is still saved.
3. Given more than five matches, when shown, then only five are listed.
4. Given the code, when reviewed, then the word threshold and minimum word length are named constants.

- **Agent implementation:** Generate SimilarArticleFinder and tests.
- **Human review and verification:** Review matching rule; manual create.
- **Integration dependencies:** Only after Level 1 acceptance.

#### E13-S02 Stale verified articles list

As a reviewer, I want a list of verified articles that are old or encountered again since verification, so that I re-read write-ups that may be out of date.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 3 | COULD | Level 2 (after Level 1 acceptance) | E12-S02 | 1 | 0.5 |

**Traceability:** FR-L2-02, BRD Section 12.2

**Acceptance criteria**

1. Given an article verified 91 days ago, when I open Stale verified articles, then it is listed (STALE_AFTER_DAYS = 90).
2. Given an article verified 10 days ago with an encounter 2 days ago, when I open the list, then it is listed.
3. Given opening the list, when it completes, then no verification status has changed.

- **Agent implementation:** Generate StaleArticleService, query, flow, tests.
- **Human review and verification:** Review date logic.
- **Integration dependencies:** Only after Level 1 acceptance.

#### E13-S03 Export one article to a text file

As a developer, I want to export an open article to a UTF-8 text file, so that I can hand it to a colleague.

| Points | Priority | Scheduled | Depends on | Human h | Agent h |
|---|---|---|---|---|---|
| 2 | COULD | Level 2 (after Level 1 acceptance) | E12-S02 | 0.5 | 0.3 |

**Traceability:** FR-L2-03, BRD Section 12.3

**Acceptance criteria**

1. Given an open article, when I choose Export and leave the path blank, then `article-<id>.txt` is written in the working directory.
2. Given the file, when opened, then it contains title, technology, tags, status, author, contributors, problem, environment, root cause, steps, solutions with snippets and current version.
3. Given an unwritable path, when I export, then a friendly error is shown.

- **Agent implementation:** Generate ArticleTextExporter, action, tests.
- **Human review and verification:** Open the exported file and check content.
- **Integration dependencies:** Only after Level 1 acceptance.

## 4. Tasks

Every story starts with a branch task and ends with a Clean Code self-review and a merge task. Owner: Agent (agent writes, human reviews in the self-review task), Human (human does it), Agent + Human (both).

### E01 Project setup and foundations

#### E01-S01 Maven project skeleton

| Task ID | Task | Owner |
|---|---|---|
| E01-S01-T01 | Create branch `feature/e01-s01-maven-project-skeleton` from `main` | Agent |
| E01-S01-T02 | Create `pom.xml`: Java 21 release, `org.xerial:sqlite-jdbc`, `junit-jupiter`, maven-surefire (unit, `*Test`), maven-failsafe (integration, `*IT`), maven-shade or jar plugin with main class `com.devconnect.app.ConsoleApp` | Agent |
| E01-S01-T03 | Create packages `com.devconnect.{app, cli, domain, service, repository, repository.sqlite, infra}` and `src/test/java/.../repository/memory`; add `ConsoleApp` with a `main` that prints the entry menu stub | Agent |
| E01-S01-T04 | Add `.gitignore` (target/, *.db, IDE folders) and `.editorconfig` (UTF-8, 4 spaces, LF, max line 120) | Agent |
| E01-S01-T05 | Write unit test `ConsoleAppSmokeTest` that proves JUnit 5 runs under `mvn test` | Agent |
| E01-S01-T06 | Add README sections: prerequisites (JDK 21, Maven 3.9), build, run, test | Agent |
| E01-S01-T07 | Run `mvn clean verify` and `java -jar`; confirm Java 21 is used and the jar starts | Human |
| E01-S01-T08 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E01-S01-T09 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

#### E01-S02 Console I/O boundary and exception hierarchy

| Task ID | Task | Owner |
|---|---|---|
| E01-S02-T01 | Create branch `feature/e01-s02-console-i-o-boundary-and-exception` from `main` | Agent |
| E01-S02-T02 | Create `ConsoleIO` interface (`print`, `readLine`, `readInt`, `readRequired`, `readOptional`, `readPassword`) and `StdConsoleIO` implementation | Agent |
| E01-S02-T03 | Create test double `ScriptedConsoleIO` (queued inputs, captured output) in src/test | Agent |
| E01-S02-T04 | Create exceptions: abstract `DevConnectException` (unchecked), `ValidationException`, `AuthorizationException`, `NotFoundException`, `DuplicateException`, `DataAccessException` | Agent |
| E01-S02-T05 | Create `Menu` interface (`show()`) and `AbstractMenu` template method: print options, read choice, dispatch, loop until Back/Sign out | Agent |
| E01-S02-T06 | Write unit tests: `readInt` re-prompts on non-number; `AbstractMenu` rejects out-of-range option; `readRequired` re-prompts on blank | Agent |
| E01-S02-T07 | Review: no business logic in `cli`; exception names and messages are meaningful | Human |
| E01-S02-T08 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E01-S02-T09 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

**CC-P0 Clean Code checkpoint (end of P0 Setup and foundations, Day 1, 10 min, Human):** Ch 1 (Clean Code) and Ch 5 (Formatting): consistent layout via .editorconfig, package structure readable top-down.

### E02 Domain model and database schema

#### E02-S01 Domain model with invariants

| Task ID | Task | Owner |
|---|---|---|
| E02-S01-T01 | Create branch `feature/e02-s01-domain-model-with-invariants` from `main` | Agent |
| E02-S01-T02 | Create enums `Role` (DEVELOPER, REVIEWER, ADMIN; `includes(Role)`) and `VerificationStatus` (UNVERIFIED, VERIFIED) | Agent |
| E02-S01-T03 | Create `User` (id, fullName, username, email, passwordHash, role, active) with `isReviewer()`, `isAdmin()`, `canAuthor()`; immutable with `withRole`/`withActive` | Agent |
| E02-S01-T04 | Create `Category` and `Tag` with static `Tag.normalize(String)` (trim, collapse to compare key) and `Category.normalizeName` | Agent |
| E02-S01-T05 | Create `Article` aggregate (fields from class diagram 1) with `isAuthoredBy`, `canBeVerifiedBy`, `canBeRatedBy`, `resetToUnverified`, `addContributor`, `nextVersionNumber` | Agent |
| E02-S01-T06 | Create `Solution` and `CodeSnippet` with required-field validation in constructors | Agent |
| E02-S01-T07 | Create immutable `ArticleVersion`, `Verification`; `Rating` (score 1-5 checked in constructor and `updateScore`); `Encounter` (LocalDate) | Agent |
| E02-S01-T08 | Create DTOs `ArticleSummary`, `SearchCriteria` (`hasAnyCriterion()`), `ArticleDraft`, `SolutionDraft`, `SnippetDraft` | Agent |
| E02-S01-T09 | Write unit tests: Tag.normalize cases; Rating rejects 0 and 6; Solution/Snippet required fields; Article.canBeVerifiedBy (author, other reviewer, developer); Article.canBeRatedBy refuses the author; Role.includes matrix | Agent |
| E02-S01-T10 | Review encapsulation and names against class diagram 1; reject anonymous getters/setters bags | Human |
| E02-S01-T11 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E02-S01-T12 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

#### E02-S02 SQLite schema and database initializer

| Task ID | Task | Owner |
|---|---|---|
| E02-S02-T01 | Create branch `feature/e02-s02-sqlite-schema-and-database-initializer` from `main` | Agent |
| E02-S02-T02 | Write `src/main/resources/schema.sql`: users (with `is_active INTEGER NOT NULL DEFAULT 1 CHECK (is_active IN (0,1))`, `role CHECK IN ('DEVELOPER','REVIEWER','ADMIN')`), categories, tags, articles (`verification_status CHECK IN ('UNVERIFIED','VERIFIED')`), solutions, code_snippets, article_tags, article_versions, verifications, ratings (`score CHECK BETWEEN 1 AND 5`), encounters, article_contributors, all `CREATE TABLE IF NOT EXISTS` | Agent |
| E02-S02-T03 | Add unique constraints: `users.username`, `users.email`, `categories.name`, `tags.name` with `COLLATE NOCASE`; composites article_tags(article_id, tag_id), article_versions(article_id, version_number), ratings(article_id, user_id), encounters(article_id, user_id, encountered_on), article_contributors(article_id, user_id) | Agent |
| E02-S02-T04 | Create `ConnectionProvider` (path from config, default `devconnect.db`; runs `PRAGMA foreign_keys = ON` on open; single shared connection for the console session) | Agent |
| E02-S02-T05 | Create `DatabaseInitializer`: execute schema.sql statements; seed 8 categories with `INSERT OR IGNORE` | Agent |
| E02-S02-T06 | Write integration test `SchemaIT` (temp DB file): 12 tables exist; FK violation rejected; score 6, role 'GUEST', status 'DONE' rejected; duplicate encounter same day rejected; 'sql' rejected when 'SQL' exists; second initialisation is idempotent | Agent |
| E02-S02-T07 | Compare schema with the ER diagram column by column; inspect the DB file in a SQLite browser | Human |
| E02-S02-T08 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E02-S02-T09 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

**CC-P1 Clean Code checkpoint (end of P1 Domain model and database schema, Day 1, 10 min, Human):** Ch 2 (Meaningful Names) and Ch 6 (Objects and Data Structures): domain names match the BRD vocabulary; entities hide data, DTOs expose it.

### E03 Persistence layer

#### E03-S01 Repository interfaces, transaction manager and in-memory implementations

| Task ID | Task | Owner |
|---|---|---|
| E03-S01-T01 | Create branch `feature/e03-s01-repository-interfaces-transaction` from `main` | Agent |
| E03-S01-T02 | Define interfaces `UserRepository`, `CategoryRepository`, `TagRepository`, `ArticleRepository`, `ArticleVersionRepository`, `ContributorRepository`, `VerificationRepository`, `SearchRepository` | Agent |
| E03-S01-T03 | Define interfaces `RatingRepository` (`saveOrUpdate`, `summaryFor`) and `EncounterRepository` (`addIfAbsent`, `countFor`, `frequentProblems`) | Agent |
| E03-S01-T04 | Define `TransactionManager` with `<T> T inTransaction(Supplier<T> work)` and `void inTransaction(Runnable work)` | Agent |
| E03-S01-T05 | Create in-memory implementations under `src/test/java/.../repository/memory` and `ImmediateTransactionManager` | Agent |
| E03-S01-T06 | Write unit tests for in-memory repositories: case-insensitive username/email lookup, id generation, composite-uniqueness behaviour | Agent |
| E03-S01-T07 | Review: interfaces expose only domain types; no `java.sql` leakage; names describe intent | Human |
| E03-S01-T08 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E03-S01-T09 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

#### E03-S02 SQLite user, category and tag repositories

| Task ID | Task | Owner |
|---|---|---|
| E03-S02-T01 | Create branch `feature/e03-s02-sqlite-user-category-and-tag` from `main` | Agent |
| E03-S02-T02 | Create `SqlExecutor` helper (`query`, `queryOne`, `update`, `insertReturningId`) using `PreparedStatement` and wrapping `SQLException` in `DataAccessException` | Agent |
| E03-S02-T03 | Write `SqliteUserRepository`: `save`, `findById`, `findByUsername`, `existsByUsername`, `existsByEmail`, `findAll`, `updateRole`, `updateActive` | Agent |
| E03-S02-T04 | Write `SqliteCategoryRepository`: `findAll` (ordered by name), `findById`, `findByName` (NOCASE), `save` | Agent |
| E03-S02-T05 | Write `SqliteTagRepository.findOrCreate(normalizedName)` with `INSERT INTO tags(name) VALUES (?) ON CONFLICT(name) DO NOTHING` then `SELECT` | Agent |
| E03-S02-T06 | Write integration tests `SqliteUserRepositoryIT`, `SqliteCategoryRepositoryIT`, `SqliteTagRepositoryIT` on a temp DB | Agent |
| E03-S02-T07 | Grep for SQL string concatenation; review mapping code and exception messages | Human |
| E03-S02-T08 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E03-S02-T09 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

#### E03-S03 SQLite article aggregate repository

| Task ID | Task | Owner |
|---|---|---|
| E03-S03-T01 | Create branch `feature/e03-s03-sqlite-article-aggregate-repository` from `main` | Agent |
| E03-S03-T02 | Write `SqliteArticleRepository.insert`: articles row, then solutions, code_snippets, article_tags; returns new id | Agent |
| E03-S03-T03 | Write `SqliteArticleRepository.findById` loading category, author, solutions with snippets, tags, contributors | Agent |
| E03-S03-T04 | Write `updateContent` (title, problem, environment, root cause, steps, status, current_version, updated_at) and `addSolution` / `addSnippet` / `updateSolution` | Agent |
| E03-S03-T05 | Write `findByAuthor`, `findAll`, `findUnverified` returning `ArticleSummary` rows | Agent |
| E03-S03-T06 | Write integration test `SqliteArticleRepositoryIT`: full round-trip; missing id; FK failure on unknown category | Agent |
| E03-S03-T07 | Review mapping correctness and that author_id is never part of any UPDATE statement | Human |
| E03-S03-T08 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E03-S03-T09 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

#### E03-S04 Version, contributor and verification repositories and JDBC transactions

| Task ID | Task | Owner |
|---|---|---|
| E03-S04-T01 | Create branch `feature/e03-s04-version-contributor-and-verification` from `main` | Agent |
| E03-S04-T02 | Write `JdbcTransactionManager`: set autoCommit false, commit on success, rollback on `RuntimeException`, restore autoCommit in `finally`; nested calls join the outer transaction | Agent |
| E03-S04-T03 | Write `SqliteArticleVersionRepository`: `insert`, `findByArticle` (ordered by version_number), `find(articleId, versionNumber)`; no update or delete | Agent |
| E03-S04-T04 | Write `SqliteContributorRepository.addIfAbsent` with `INSERT ... ON CONFLICT(article_id, user_id) DO NOTHING`; `findByArticle` | Agent |
| E03-S04-T05 | Write `SqliteVerificationRepository`: `insert`, `findLatest(articleId)` | Agent |
| E03-S04-T06 | Write integration test `JdbcTransactionManagerIT`: rollback of two inserts when the second throws; nested join behaviour | Agent |
| E03-S04-T07 | Review rollback path and connection state after failure | Human |
| E03-S04-T08 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E03-S04-T09 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

**CC-P2 Clean Code checkpoint (end of P2 Persistence layer, Day 2, 10 min, Human):** Ch 8 (Boundaries) and Ch 7 (Error Handling): JDBC hidden behind interfaces; SQLException wrapped, never returned as null.

### E04 Authentication and roles

#### E04-S01 Register a developer account

| Task ID | Task | Owner |
|---|---|---|
| E04-S01-T01 | Create branch `feature/e04-s01-register-a-developer-account` from `main` | Agent |
| E04-S01-T02 | Create `PasswordHasher` interface and `Pbkdf2PasswordHasher` (PBKDF2WithHmacSHA256, random 16-byte salt, `ITERATIONS` named constant, stored as `iterations:salt:hash` Base64, constant-time `matches`) | Agent |
| E04-S01-T03 | Implement `AuthService.register(RegistrationRequest)`: required fields, case-insensitive duplicate checks, role DEVELOPER, store hash only | Agent |
| E04-S01-T04 | Add Register option to `AuthMenu` (password read with `readPassword`, never echoed) | Agent |
| E04-S01-T05 | Write unit tests (`AuthServiceTest`, in-memory repo, fake hasher): new user is DEVELOPER; duplicate username in other case refused; duplicate email refused; each blank field refused | Agent |
| E04-S01-T06 | Write unit test `Pbkdf2PasswordHasherTest`: hash differs from input, same password gives different hashes, `matches` true/false | Agent |
| E04-S01-T07 | Register through the console; inspect the users row; confirm no plain password anywhere | Human |
| E04-S01-T08 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E04-S01-T09 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

#### E04-S02 Sign in, sign out and session

| Task ID | Task | Owner |
|---|---|---|
| E04-S02-T01 | Create branch `feature/e04-s02-sign-in-sign-out-and-session` from `main` | Agent |
| E04-S02-T02 | Create `SessionContext` (`login`, `logout`, `getCurrentUser`, `isSignedIn`) per class diagram 2 | Agent |
| E04-S02-T03 | Implement `AuthService.login(username, password)`: generic failure message; `is_active = 0` refused after password check | Agent |
| E04-S02-T04 | Wire Sign in and Sign out into `AuthMenu` and the main menus | Agent |
| E04-S02-T05 | Write unit tests: valid login; wrong password; unknown username; deactivated user refused; logout clears session | Agent |
| E04-S02-T06 | Manual run: sign in, sign out, wrong password, deactivated user (set flag via SQL for now) | Human |
| E04-S02-T07 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E04-S02-T08 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

#### E04-S03 Role-based menus and access policy

| Task ID | Task | Owner |
|---|---|---|
| E04-S03-T01 | Create branch `feature/e04-s03-role-based-menus-and-access-policy` from `main` | Agent |
| E04-S03-T02 | Create `AccessPolicy` (`requireAuthor` = DEVELOPER or REVIEWER, `requireReviewer`, `requireAdmin`, `requireReviewerOrAdmin` for viewing, adding and renaming categories) throwing `AuthorizationException` | Agent |
| E04-S03-T03 | Create `DeveloperMenu`, `ReviewerMenu` (extends DeveloperMenu, adds reviewer options) and `AdminMenu`, all extending `AbstractMenu` | Agent |
| E04-S03-T04 | Create `MainMenuFactory.forUser(User)` selecting the menu by role (polymorphism, no role switch in menus) | Agent |
| E04-S03-T05 | Create `AppContext` composition root wiring SQLite repositories, `JdbcTransactionManager` and services; `ConsoleApp.run` loop (init DB, entry menu, role menu, Exit) | Agent |
| E04-S03-T06 | Write unit tests: `AccessPolicyTest` matrix (3 roles x author, reviewer, admin, category-manager actions); `MainMenuFactoryTest` option list per role, including no category option for DEVELOPER and no authoring options for ADMIN | Agent |
| E04-S03-T07 | Sign in as the demo DEVELOPER, REVIEWER and ADMIN (from E11-S01) and compare menus with BRD Section 5, the use case diagram and the Q3/Q4 decisions | Human |
| E04-S03-T08 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E04-S03-T09 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

**CC-P3 Clean Code checkpoint (end of P3 Authentication and roles, Day 3, 10 min, Human):** Ch 3 (Functions) and Ch 7 (Error Handling): small single-purpose functions in AuthService; exceptions instead of error codes.

### E05 Article creation and viewing

#### E05-S01 Create a knowledge article

| Task ID | Task | Owner |
|---|---|---|
| E05-S01-T01 | Create branch `feature/e05-s01-create-a-knowledge-article` from `main` | Agent |
| E05-S01-T02 | Create `ArticleValidator` for `ArticleDraft`: title, category, problem, steps, at least one solution; delegates solution/snippet checks to domain constructors | Agent |
| E05-S01-T03 | Implement `ArticleService.createArticle(ArticleDraft, User author)`: access check, validate, resolve category, normalise and reuse tags, set UNVERIFIED and version 1, insert inside `TransactionManager` | Agent |
| E05-S01-T04 | Create `CreateArticleFlow` (cli): prompts a-i from BRD Section 5, numbered category list, repeat loops for tags, solutions and snippets | Agent |
| E05-S01-T05 | Write unit tests: each missing required field refused and repository untouched; new article is UNVERIFIED v1 with author; article saved with one solution and no snippets; article saved with two snippets; ' Deadlock ' reuses 'deadlock'; ADMIN refused | Agent |
| E05-S01-T06 | Write integration test `CreateArticleIT`: forced snippet insert failure rolls back the whole article | Agent |
| E05-S01-T07 | Create an article in the console; inspect the five tables; check prompts are clear | Human |
| E05-S01-T08 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E05-S01-T09 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

#### E05-S02 Open an article by id

| Task ID | Task | Owner |
|---|---|---|
| E05-S02-T01 | Create branch `feature/e05-s02-open-an-article-by-id` from `main` | Agent |
| E05-S02-T02 | Create `ArticleDetails` read model (article, author name, contributor names, latest verification, version list); rating and encounter fields are added in E09 | Agent |
| E05-S02-T03 | Implement `ArticleService.getArticleDetails(id)` throwing `NotFoundException` | Agent |
| E05-S02-T04 | Create `ArticleView` renderer and `OpenArticleFlow` with an action submenu (Back for now) | Agent |
| E05-S02-T05 | Write unit tests: missing id throws NotFound; reading leaves status unchanged; details include tags, solutions, snippets, author, contributors | Agent |
| E05-S02-T06 | Open articles in the console; check readability and messages | Human |
| E05-S02-T07 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E05-S02-T08 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

#### E05-S03 List my articles

| Task ID | Task | Owner |
|---|---|---|
| E05-S03-T01 | Create branch `feature/e05-s03-list-my-articles` from `main` | Agent |
| E05-S03-T02 | Implement `ArticleService.listByAuthor(User)` using `ArticleRepository.findByAuthor` | Agent |
| E05-S03-T03 | Create `MyArticlesFlow` and add the option to `DeveloperMenu` | Agent |
| E05-S03-T04 | Write unit tests: only authored articles; contributor articles excluded; empty message | Agent |
| E05-S03-T05 | Manual check with two users | Human |
| E05-S03-T06 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E05-S03-T07 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

**CC-P4 Clean Code checkpoint (end of P4 Article creation and viewing, Day 3, 10 min, Human):** Ch 3 (Functions) and Ch 4 (Comments): createArticle reads as steps; delete comments that restate code.

### E06 Search

#### E06-S01 Search by keyword

| Task ID | Task | Owner |
|---|---|---|
| E06-S01-T01 | Create branch `feature/e06-s01-search-by-keyword` from `main` | Agent |
| E06-S01-T02 | Implement `SearchService.search(SearchCriteria)`: reject when `!criteria.hasAnyCriterion()` (BR-11) | Agent |
| E06-S01-T03 | Write `SqliteSearchRepository` keyword query: LEFT JOIN solutions, code_snippets, article_tags, tags; `LOWER(col) LIKE ? ESCAPE '\'` on the 8 fields; `SELECT DISTINCT` article ids | Agent |
| E06-S01-T04 | Join the category name and map each result row to `ArticleSummary` (id, title, technology, status); rating and encounter aggregates are added in E09 | Agent |
| E06-S01-T05 | Create `LikePattern.contains(keyword)` escaping `\`, `%`, `_` | Agent |
| E06-S01-T06 | Create `SearchFlow` (cli) printing the result table | Agent |
| E06-S01-T07 | Write unit tests (`SearchServiceTest`): empty criteria refused; keyword-only accepted; `LikePatternTest` | Agent |
| E06-S01-T08 | Write integration test `SearchIT`: case-insensitive match in each of the 8 fields; no duplicate rows; '100%' literal; no-match empty list | Agent |
| E06-S01-T09 | Review the SQL and run manual searches on test data | Human |
| E06-S01-T10 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E06-S01-T11 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

#### E06-S02 Filter search by technology, tag and status

| Task ID | Task | Owner |
|---|---|---|
| E06-S02-T01 | Create branch `feature/e06-s02-filter-search-by-technology-tag-and` from `main` | Agent |
| E06-S02-T02 | Extend `SearchCriteria` with `categoryId`, `tag`, `status`; create `SearchQueryBuilder` that appends AND clauses and collects parameters | Agent |
| E06-S02-T03 | Extend `SearchFlow` with optional prompts: technology (numbered list), tag, status (any / verified / unverified) | Agent |
| E06-S02-T04 | Write integration tests in `SearchIT`: each single filter; all filters combined; tag normalised; status any | Agent |
| E06-S02-T05 | Write unit test: filter-only criteria accepted by `SearchService` | Agent |
| E06-S02-T06 | Run combined searches; review builder for parameter/clause order mistakes | Human |
| E06-S02-T07 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E06-S02-T08 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

**CC-P5 Clean Code checkpoint (end of P5 Search, Day 3, 10 min, Human):** Ch 3 (Functions) and Ch 2 (Names): query builder functions do one thing; clear names for SQL fragments.

### E07 Editing, versioning and contributors

#### E07-S01 Edit an article with a transactional version snapshot

| Task ID | Task | Owner |
|---|---|---|
| E07-S01-T01 | Create branch `feature/e07-s01-edit-an-article-with-a-transactional` from `main` | Agent |
| E07-S01-T02 | Create `ArticleSnapshotFormatter`: labelled plain text of title, problem, environment, root cause, steps, and every solution with its snippets | Agent |
| E07-S01-T03 | Create `ArticleRevisionWriter.saveRevision(article, editor, changeNote, change)`: inside `TransactionManager` insert `ArticleVersion(N, snapshot)`, apply change, set version N+1, `resetToUnverified`, update `updated_at` | Agent |
| E07-S01-T04 | Implement `ArticleService.editArticle(articleId, ArticleEdit, User editor, String changeNote)`: access check, note required, detect no-op, delegate to `ArticleRevisionWriter` | Agent |
| E07-S01-T05 | Create `EditArticleFlow` (cli): shows each current value, Enter keeps it, prompts change note; add Edit to `OpenArticleFlow` | Agent |
| E07-S01-T06 | Write unit tests: version +1; history row holds previous text; VERIFIED becomes UNVERIFIED; blank note refused; no-op refused; author unchanged | Agent |
| E07-S01-T07 | Write integration test `EditTransactionIT`: pre-insert a conflicting version row, attempt edit, assert article row and contributors unchanged | Agent |
| E07-S01-T08 | Review transaction code; edit a verified article in the console and inspect articles and article_versions | Human |
| E07-S01-T09 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E07-S01-T10 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

#### E07-S02 Add or edit solutions, snippets and tags during an edit

| Task ID | Task | Owner |
|---|---|---|
| E07-S02-T01 | Create branch `feature/e07-s02-add-or-edit-solutions-snippets-and-tags` from `main` | Agent |
| E07-S02-T02 | Implement `ArticleService.addSolution`, `addSnippet`, `editSolution`, `addTags` through `ArticleRevisionWriter` | Agent |
| E07-S02-T03 | Extend `EditArticleFlow` with a submenu: Edit text, Add solution, Add snippet, Edit solution text, Add tags | Agent |
| E07-S02-T04 | Write unit tests: add solution increments version and resets status; snapshot contains old solutions; invalid solution refused; non-author added as contributor | Agent |
| E07-S02-T05 | Manual run; read snapshot text in article_versions | Human |
| E07-S02-T06 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E07-S02-T07 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

#### E07-S03 Record contributors

| Task ID | Task | Owner |
|---|---|---|
| E07-S03-T01 | Create branch `feature/e07-s03-record-contributors` from `main` | Agent |
| E07-S03-T02 | Add `ContributorRepository.addIfAbsent` call to `ArticleRevisionWriter` when editor is not the author | Agent |
| E07-S03-T03 | Render contributor full names in `ArticleView` | Agent |
| E07-S03-T04 | Write unit tests: other editor added once after two edits; author not added; author id unchanged | Agent |
| E07-S03-T05 | Edit as a second user; open the article and check author and contributors | Human |
| E07-S03-T06 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E07-S03-T07 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

#### E07-S04 List and read version history

| Task ID | Task | Owner |
|---|---|---|
| E07-S04-T01 | Create branch `feature/e07-s04-list-and-read-version-history` from `main` | Agent |
| E07-S04-T02 | Implement `ArticleService.listVersions(articleId)` and `getVersion(articleId, versionNumber)` (NotFound for missing) | Agent |
| E07-S04-T03 | Create `VersionHistoryFlow`: table of version, editor, saved at, change note plus current row; open one to print its snapshot | Agent |
| E07-S04-T04 | Write unit tests: versions run 1..N with no gaps after several edits; missing version throws NotFound; snapshot of v1 equals original text | Agent |
| E07-S04-T05 | Edit twice in the console and compare version 1 with the original text | Human |
| E07-S04-T06 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E07-S04-T07 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

**CC-P6 Clean Code checkpoint (end of P6 Editing, versioning and contributors, Day 4, 10 min, Human):** Ch 10 (Classes) and Ch 7 (Error Handling): ArticleRevisionWriter has one reason to change; rollback path explicit.

### E08 Verification

#### E08-S01 Review queue of unverified articles

| Task ID | Task | Owner |
|---|---|---|
| E08-S01-T01 | Create branch `feature/e08-s01-review-queue-of-unverified-articles` from `main` | Agent |
| E08-S01-T02 | Implement `VerificationService.getUnverifiedQueue(User reviewer)` with `AccessPolicy.requireReviewer` | Agent |
| E08-S01-T03 | Use `SqliteArticleRepository.findUnverified` (author name, version, updated_at; ordered oldest first) | Agent |
| E08-S01-T04 | Create `ReviewQueueFlow` and add it to `ReviewerMenu` | Agent |
| E08-S01-T05 | Write unit tests: only UNVERIFIED listed; empty queue; DEVELOPER and ADMIN refused | Agent |
| E08-S01-T06 | Manual: sign in as alice (DEVELOPER) and create two articles; sign in as rita (REVIEWER) and open the queue | Human |
| E08-S01-T07 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E08-S01-T08 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

#### E08-S02 Verify or return an article to unverified

| Task ID | Task | Owner |
|---|---|---|
| E08-S02-T01 | Create branch `feature/e08-s02-verify-or-return-an-article-to` from `main` | Agent |
| E08-S02-T02 | Implement `VerificationService.setStatus(articleId, reviewer, status, note)`: require reviewer, refuse author, require note; in one transaction insert into verifications and update articles.verification_status | Agent |
| E08-S02-T03 | Show latest verification (reviewer name, reviewed_at, note) in `ArticleView` | Agent |
| E08-S02-T04 | Create `VerifyArticleFlow` (from the queue or by id): choose Verified / Unverified, prompt note | Agent |
| E08-S02-T05 | Write unit tests: other reviewer verifies; author-reviewer refused; blank note refused; developer refused; admin refused; return to unverified with note | Agent |
| E08-S02-T06 | Write integration test `VerificationFlowIT` on a temp DB: load demo users; alice (DEVELOPER) creates an article; rita (REVIEWER) sees it in the review queue, verifies it with a note, and the second developer bob opens it and sees Verified with reviewer, time and note | Agent |
| E08-S02-T07 | Manual, same sequence: alice creates, rita verifies, rita refused on her own article, bob sees Verified | Human |
| E08-S02-T08 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E08-S02-T09 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

**CC-P7 Clean Code checkpoint (end of P7 Verification, Day 4, 10 min, Human):** Ch 9 (Unit Tests): one concept per test, F.I.R.S.T., readable Given/When/Then test names.

### E09 Ratings, encounters and frequent problems

#### E09-S01 Rate an article

| Task ID | Task | Owner |
|---|---|---|
| E09-S01-T01 | Create branch `feature/e09-s01-rate-an-article` from `main` | Agent |
| E09-S01-T02 | Implement `RatingService.rate(articleId, User, int score)`: `AccessPolicy.requireAuthor`, score checked by `Rating`; author refused via `Article.canBeRatedBy` | Agent |
| E09-S01-T03 | Write `SqliteRatingRepository.saveOrUpdate` using `INSERT ... ON CONFLICT(article_id, user_id) DO UPDATE SET score = excluded.score, updated_at = excluded.updated_at`, and `summaryFor(articleId)` | Agent |
| E09-S01-T04 | Create `RatingSummary` value object (average rounded to one decimal, count, `Optional` average when count is 0) | Agent |
| E09-S01-T05 | Add the rating line to `ArticleView` and the average and rating count columns to search results (`SqliteSearchRepository` correlated subquery) and `ArticleDetails` | Agent |
| E09-S01-T06 | Add Rate action to `OpenArticleFlow`; non-number input refused | Agent |
| E09-S01-T07 | Write unit tests: score 0 and 6 refused; author cannot rate own article; second rating replaces first; average 4.5; unrated shows no average; ADMIN refused | Agent |
| E09-S01-T08 | Rate, re-rate and self-rate in the console; check the article view and a search result row | Human |
| E09-S01-T09 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E09-S01-T10 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

#### E09-S02 Log 'I encountered this'

| Task ID | Task | Owner |
|---|---|---|
| E09-S02-T01 | Create branch `feature/e09-s02-log-i-encountered-this` from `main` | Agent |
| E09-S02-T02 | Implement `EncounterService.logEncounter(articleId, User)` using an injected `java.time.Clock`; returns whether a new row was stored | Agent |
| E09-S02-T03 | Write `SqliteEncounterRepository.addIfAbsent` with `INSERT ... ON CONFLICT(article_id, user_id, encountered_on) DO NOTHING`, using the update count; and `countFor(articleId)` | Agent |
| E09-S02-T04 | Add the encounter count to `ArticleView`, `ArticleDetails` and search results (`SqliteSearchRepository` correlated subquery) | Agent |
| E09-S02-T05 | Add 'I encountered this' action to `OpenArticleFlow` with distinct messages for logged / already logged | Agent |
| E09-S02-T06 | Write unit tests with a fixed `Clock`: second log same day ignored; next day counted; author allowed; ADMIN refused | Agent |
| E09-S02-T07 | Log twice in the console; check the count | Human |
| E09-S02-T08 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E09-S02-T09 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

#### E09-S03 Frequently encountered problems

| Task ID | Task | Owner |
|---|---|---|
| E09-S03-T01 | Create branch `feature/e09-s03-frequently-encountered-problems` from `main` | Agent |
| E09-S03-T02 | Implement `EncounterService.getFrequentProblems(Optional<Integer> categoryId)` | Agent |
| E09-S03-T03 | Write `SqliteEncounterRepository.frequentProblems`: `GROUP BY` article `HAVING COUNT(*) >= 1 ORDER BY count DESC, title ASC`, optional category parameter | Agent |
| E09-S03-T04 | Create `FrequentProblemsFlow` and add it to `DeveloperMenu` | Agent |
| E09-S03-T05 | Write tests: zero-count article absent; tie ordered by title; technology filter (unit + `FrequentProblemsIT`) | Agent |
| E09-S03-T06 | Check the list against seeded encounters | Human |
| E09-S03-T07 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E09-S03-T08 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

**CC-P8 Clean Code checkpoint (end of P8 Ratings, encounters and frequent problems, Future backlog, 10 min, Human):** Ch 6 (Objects and Data Structures) and Ch 9 (Unit Tests): RatingSummary as a value object; Clock-based tests are fast and repeatable.

### E10 Admin features and reports

#### E10-S01 Admin views all users

| Task ID | Task | Owner |
|---|---|---|
| E10-S01-T01 | Create branch `feature/e10-s01-admin-views-all-users` from `main` | Agent |
| E10-S01-T02 | Implement `UserAdminService.listUsers(User admin)` with `AccessPolicy.requireAdmin` | Agent |
| E10-S01-T03 | Create `UserListFlow` in `AdminMenu` (table without password hash) | Agent |
| E10-S01-T04 | Write unit tests: admin sees all users; reviewer and developer refused | Agent |
| E10-S01-T05 | Manual check as admin | Human |
| E10-S01-T06 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E10-S01-T07 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

#### E10-S02 Admin changes a user's role

| Task ID | Task | Owner |
|---|---|---|
| E10-S02-T01 | Create branch `feature/e10-s02-admin-changes-a-user-s-role` from `main` | Agent |
| E10-S02-T02 | Implement `UserAdminService.changeRole(User admin, int userId, Role role)`: require admin, user exists, own role change refused, demotion of the last active ADMIN refused (Q7); add `UserRepository.countActiveAdmins` (SQLite and in-memory) | Agent |
| E10-S02-T03 | Create `ChangeRoleFlow` in `AdminMenu`: pick user id, show current role, choose new role | Agent |
| E10-S02-T04 | Write unit tests: developer to reviewer; reviewer to developer; unknown user; non-admin refused; own role refused; last active admin demotion refused; second admin demoted successfully; deactivated admin does not count as active | Agent |
| E10-S02-T05 | Promote a developer and sign in as them to see the reviewer menu; try changing own role and demoting the only admin | Human |
| E10-S02-T06 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E10-S02-T07 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

#### E10-S03 Admin activates or deactivates an account

| Task ID | Task | Owner |
|---|---|---|
| E10-S03-T01 | Create branch `feature/e10-s03-admin-activates-or-deactivates-an` from `main` | Agent |
| E10-S03-T02 | Implement `UserAdminService.setActive(User admin, int userId, boolean active)`: require admin, user exists, own deactivation refused, deactivation of the last active ADMIN refused (Q7) | Agent |
| E10-S03-T03 | Create `ActivationFlow` in `AdminMenu` showing current status and asking for confirmation | Agent |
| E10-S03-T04 | Write unit tests: deactivate then login refused; reactivate then login works; non-admin refused; self-deactivation refused; last active admin deactivation refused; second admin deactivated successfully | Agent |
| E10-S03-T05 | Manual: deactivate, attempt sign-in, reactivate, sign in; attempt to deactivate own account | Human |
| E10-S03-T06 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E10-S03-T07 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

#### E10-S04 Admin views all articles

| Task ID | Task | Owner |
|---|---|---|
| E10-S04-T01 | Create branch `feature/e10-s04-admin-views-all-articles` from `main` | Agent |
| E10-S04-T02 | Implement `ArticleService.listAll(User admin)` with `AccessPolicy.requireAdmin` | Agent |
| E10-S04-T03 | Create `AllArticlesFlow` in `AdminMenu` | Agent |
| E10-S04-T04 | Write unit tests: admin gets all; developer and reviewer refused | Agent |
| E10-S04-T05 | Manual check as admin | Human |
| E10-S04-T06 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E10-S04-T07 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

#### E10-S05 View, add and rename technology categories

| Task ID | Task | Owner |
|---|---|---|
| E10-S05-T01 | Create branch `feature/e10-s05-view-add-and-rename-technology` from `main` | Agent |
| E10-S05-T02 | Implement `CategoryService.listCategories(User)` and `addCategory(User, String name)`: `AccessPolicy.requireReviewerOrAdmin`; trim; blank and case-insensitive duplicate refused | Agent |
| E10-S05-T03 | Implement `CategoryService.renameCategory(User admin, int categoryId, String newName)`: `requireAdmin`; unknown id throws NotFound; duplicate refused unless it is the same category differing only in case | Agent |
| E10-S05-T04 | Add `CategoryRepository.rename(id, newName)` to `SqliteCategoryRepository` (`UPDATE categories SET name = ? WHERE id = ?`) and the in-memory repository | Agent |
| E10-S05-T05 | Create `CategoriesFlow` (list + add) in `ReviewerMenu` and `ManageCategoriesFlow` (list + add + rename) in `AdminMenu`; no delete option | Agent |
| E10-S05-T06 | Write unit tests: reviewer lists and adds; admin lists, adds and renames; reviewer rename refused; developer list/add/rename refused; 'sql' refused when 'SQL' exists; 'SQL' to 'Sql' allowed; blank refused; article shows renamed category | Agent |
| E10-S05-T07 | Write integration test `SqliteCategoryRepositoryIT` rename case: rename keeps the same id, so articles stay linked | Agent |
| E10-S05-T08 | Add a category as reviewer, rename as admin, create an article with it; confirm reviewer has no rename option and nobody has delete | Human |
| E10-S05-T09 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E10-S05-T10 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

#### E10-S06 Knowledge-base summary

| Task ID | Task | Owner |
|---|---|---|
| E10-S06-T01 | Create branch `feature/e10-s06-knowledge-base-summary` from `main` | Agent |
| E10-S06-T02 | Create `ReportRepository` interface and `SqliteReportRepository` (counts, count by technology, top 5 by encounters) | Agent |
| E10-S06-T03 | Implement `ReportService.knowledgeBaseSummary(User)` returning a `KnowledgeBaseSummary` value object | Agent |
| E10-S06-T04 | Create `SummaryFlow` in `ReviewerMenu` and `AdminMenu` | Agent |
| E10-S06-T05 | Write tests: counts correct; empty database; developer refused (unit + `ReportIT`) | Agent |
| E10-S06-T06 | Compare the summary with demo data by hand | Human |
| E10-S06-T07 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E10-S06-T08 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

**CC-P9 Clean Code checkpoint (end of P9 Admin features and reports, Day 5, 10 min, Human):** Ch 10 (Classes) and Ch 2 (Names): UserAdminService small and cohesive; no flag arguments where a named method reads better.

### E11 Demo data, hardening and error handling

#### E11-S01 Load demo users

| Task ID | Task | Owner |
|---|---|---|
| E11-S01-T01 | Create branch `feature/e11-s01-load-demo-users` from `main` | Agent |
| E11-S01-T02 | Create `DemoDataService.load()` (users part): insert admin, rita, alice, bob via `AuthService`/`PasswordHasher` in one transaction; refuse when already loaded | Agent |
| E11-S01-T03 | Add Load demo data to `AuthMenu` | Agent |
| E11-S01-T04 | Write unit tests: 4 users with correct roles; second load refused with 'Demo data is already loaded' and no duplicates; passwords stored hashed | Agent |
| E11-S01-T05 | Add demo credentials table to README; sign in as each demo user | Human |
| E11-S01-T06 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E11-S01-T07 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

#### E11-S02 Load demo articles, ratings and encounters

| Task ID | Task | Owner |
|---|---|---|
| E11-S02-T01 | Create branch `feature/e11-s02-load-demo-articles-ratings-and` from `main` | Agent |
| E11-S02-T02 | Create `DemoArticles` fixture: 4 fictional articles from BRD Module 12 with solutions, snippets and tags | Agent |
| E11-S02-T03 | Extend `DemoDataService.load()`: create via `ArticleService`, edit C++ article as bob (contributor), verify SQL and Java as rita, add ratings and encounters with dates from `Clock` minus N days | Agent |
| E11-S02-T04 | Write tests: frequent problems non-empty after load; contributor present on C++ article; second load refused with no duplicates; fixture text has no 'password=', 'token', 'secret', 'key=' strings | Agent |
| E11-S02-T05 | Read all fixture text for secrets or real company data | Human |
| E11-S02-T06 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E11-S02-T07 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

#### E11-S03 Error handling, clean exit and restart persistence

| Task ID | Task | Owner |
|---|---|---|
| E11-S03-T01 | Create branch `feature/e11-s03-error-handling-clean-exit-and-restart` from `main` | Agent |
| E11-S03-T02 | Add exception handling in `AbstractMenu` (DevConnectException -> message) and `ConsoleApp` (unexpected -> generic message) | Agent |
| E11-S03-T03 | Handle EOF / no-more-input in `StdConsoleIO` as an exit signal; close `ConnectionProvider` on Exit and in a shutdown hook | Agent |
| E11-S03-T04 | Write integration test `RestartPersistenceIT`: create user and article on a file DB, close, reopen, assert present | Agent |
| E11-S03-T05 | Write unit test: abandoned `CreateArticleFlow` (EOF mid-way) writes nothing | Agent |
| E11-S03-T06 | Exploratory test: letters for numbers, blanks, huge ids, Ctrl+Z/Ctrl+D; confirm no stack trace or SQL shown | Human |
| E11-S03-T07 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E11-S03-T08 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

**CC-P10 Clean Code checkpoint (end of P10 Demo data, hardening and error handling, Day 5, 10 min, Human):** Ch 7 (Error Handling) and Ch 8 (Boundaries): one top-level handler; console and JDBC boundaries wrapped.

### E12 Documentation and final demo

#### E12-S01 README and architecture notes

| Task ID | Task | Owner |
|---|---|---|
| E12-S01-T01 | Create branch `feature/e12-s01-readme-and-architecture-notes` from `main` | Agent |
| E12-S01-T02 | Write README: purpose, prerequisites, build/run/test, demo accounts, menu map per role, layer diagram (text), BR-to-class table, known limitations and backlog | Agent |
| E12-S01-T03 | Follow the README from a fresh local clone and fix every gap | Human |
| E12-S01-T04 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E12-S01-T05 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

#### E12-S02 End-to-end MVP acceptance and demo rehearsal

| Task ID | Task | Owner |
|---|---|---|
| E12-S02-T01 | Create branch `feature/e12-s02-end-to-end-mvp-acceptance-and-demo` from `main` | Agent |
| E12-S02-T02 | Write `DemoWorkflowIT`: scripted console session on a temp DB; load demo users first, then the 8 MVP steps in order, with the developer's article (step 2) as the one rita verifies (step 4) | Agent |
| E12-S02-T03 | Run `mvn clean verify`; fix defects found (each fix on a `fix/` branch with a test) | Agent + Human |
| E12-S02-T04 | Manual rehearsal of the 8 steps on a fresh DB, then again after restart | Human |
| E12-S02-T05 | Add 'Demo walkthrough' section to README with the exact steps and accounts | Agent |
| E12-S02-T06 | Tag `v1.0-mvp` on main locally | Human |
| E12-S02-T07 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E12-S02-T08 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

**CC-P11 Clean Code checkpoint (end of P11 Documentation and final demo, Day 5, 10 min, Human):** Ch 4 (Comments) and Ch 1: final pass over the whole codebase; README replaces explanatory comments.

### E13 Level 2 aids (future backlog)

#### E13-S01 Similar-article warning on create

| Task ID | Task | Owner |
|---|---|---|
| E13-S01-T01 | Create branch `feature/e13-s01-similar-article-warning-on-create` from `main` | Agent |
| E13-S01-T02 | Create `TitleWords.significant(title)` (trim, case fold, split, drop words shorter than `MIN_WORD_LENGTH`) | Agent |
| E13-S01-T03 | Create `SimilarArticleFinder.find(title, tags)` (>= `MIN_SHARED_WORDS` title words, or 1 word + shared tag; max 5) | Agent |
| E13-S01-T04 | Show matches in `CreateArticleFlow` before confirmation | Agent |
| E13-S01-T05 | Write unit tests: two shared words match; one word + shared tag match; short words ignored; save still allowed | Agent |
| E13-S01-T06 | Manual create with a near-duplicate title | Human |
| E13-S01-T07 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E13-S01-T08 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

#### E13-S02 Stale verified articles list

| Task ID | Task | Owner |
|---|---|---|
| E13-S02-T01 | Create branch `feature/e13-s02-stale-verified-articles-list` from `main` | Agent |
| E13-S02-T02 | Create `StaleArticleService.findStale(User reviewer)` with `STALE_AFTER_DAYS` constant and injected `Clock` | Agent |
| E13-S02-T03 | Write SQL: latest VERIFIED verification per article older than cutoff, or any encounter after it | Agent |
| E13-S02-T04 | Create `StaleArticlesFlow` in `ReviewerMenu` | Agent |
| E13-S02-T05 | Write tests: 91-day-old verified listed; recent with later encounter listed; status unchanged | Agent |
| E13-S02-T06 | Review date boundary handling | Human |
| E13-S02-T07 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E13-S02-T08 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

#### E13-S03 Export one article to a text file

| Task ID | Task | Owner |
|---|---|---|
| E13-S03-T01 | Create branch `feature/e13-s03-export-one-article-to-a-text-file` from `main` | Agent |
| E13-S03-T02 | Create `ArticleTextExporter.export(ArticleDetails, Path)` writing UTF-8 | Agent |
| E13-S03-T03 | Add Export action to `OpenArticleFlow` (blank path -> `article-<id>.txt`) | Agent |
| E13-S03-T04 | Write tests: file contains required sections; default file name; IOException becomes friendly message | Agent |
| E13-S03-T05 | Export and read the file | Human |
| E13-S03-T06 | Self-review the diff against the Clean Code checklist (names, small functions, no duplication, no redundant comments, exceptions not error codes, parameterised SQL, rules in services/domain not menus) | Human |
| E13-S03-T07 | Run `mvn clean verify`; confirm small commits with meaningful messages; merge `--no-ff` into `main` when the Definition of Done is met; delete the branch | Human |

**CC-P12 Clean Code checkpoint (end of P12 Level 2 (future backlog), Level 2 (after Level 1 acceptance), 10 min, Human):** Ch 2, Ch 3 and Ch 10 review of Level 2 additions.

## 5. Definition of Done (every story)

- [ ] Code compiles: `mvn clean verify` is green on the branch and again on `main` after the merge.
- [ ] Every acceptance criterion, including each negative case, has an automated test (unit test with in-memory repositories, or `*IT` for SQL behaviour).
- [ ] Business rules are enforced in domain or service classes; menus only collect input and print results.
- [ ] Services depend only on repository interfaces; no `java.sql` import outside `repository.sqlite` and `infra`.
- [ ] No SQL built by string concatenation or `String.format`; every value goes through a `PreparedStatement` parameter.
- [ ] Multi-step writes run inside `TransactionManager.inTransaction`.
- [ ] Passwords never appear in plain text in the database, console output, logs, tests' expected output or demo data.
- [ ] No duplicated logic (validation, normalisation, access checks each live in one place).
- [ ] Names reviewed (intention-revealing, BRD vocabulary); functions small and doing one thing; no commented-out code; comments only where the code cannot say it.
- [ ] Errors reach the user as clear messages; no stack trace or SQL text is shown.
- [ ] Manual check task done in the running console.
- [ ] Commits are small with meaningful messages; branch merged `--no-ff` into `main` and deleted.
- [ ] README updated when the story adds a menu option, a command, a demo account or a known limitation.

## 6. Traceability matrix

"Delivered in week" = yes when at least one MUST story implements the requirement. **BACKLOG** marks a requirement whose implementing stories are SHOULD/COULD only. **NO STORY** would mark an uncovered requirement.

### Functional requirements

| ID | Requirement | Source | Stories | Delivered in week |
|---|---|---|---|---|
| FR-01 | Register with full name, username, email and password; new account is always DEVELOPER | BRD Module 1, IC-1 | E04-S01 | yes |
| FR-02 | Username and email are unique, compared without regard to case | BRD Module 1 | E03-S02, E04-S01 | yes |
| FR-03 | Password stored only as a hash; never written in plain text to the database, console or logs | BRD Module 1 | E04-S01 | yes |
| FR-04 | Sign in; reject unknown username or wrong password | BRD Module 1 | E04-S02 | yes |
| FR-05 | A deactivated user cannot sign in (users.is_active) | IC-3 | E02-S02, E04-S02, E10-S03 | yes |
| FR-06 | Keep the signed-in user and role for the session; sign out clears it | BRD Module 1 | E04-S02 | yes |
| FR-07 | Role-specific main menu for DEVELOPER, REVIEWER and ADMIN | BRD Section 5, IC-1 | E04-S03 | yes |
| FR-08 | Create an article with required fields and at least one solution; saved as version 1, Unverified, author = signed-in user | BRD Module 2 | E03-S03, E05-S01 | yes |
| FR-09 | Open an article by id showing full text, solutions, snippets, tags, author, contributors, verification, rating, encounters, versions (rating and encounter values added by E09) | BRD Module 2, Section 5 | E03-S03, E05-S02, E09-S01, E09-S02 | yes |
| FR-10 | Edit an article (body fields and change note) | BRD Module 2 | E07-S01 | yes |
| FR-11 | List my articles | BRD Module 2 | E05-S03 | **BACKLOG** |
| FR-12 | Solution title and explanation required; snippet language and code required, explanation optional | BRD Module 3 | E02-S01, E05-S01, E07-S02 | yes |
| FR-13 | Adding or editing a solution or snippet follows the same version and verification rules as an article edit | BRD Module 3 | E07-S01, E07-S02 | yes |
| FR-14 | Choose one category per article from the list; database seeded with 8 categories | BRD Module 4, Section 6.2 | E02-S02, E05-S01 | yes |
| FR-15 | Categories: DEVELOPER cannot add or manage; REVIEWER views and adds; ADMIN views, adds and renames; deletion outside the MVP; name required and unique ignoring case | BRD Module 4, IC-2, IC-4, Q4 | E10-S05 | **BACKLOG** |
| FR-16 | Tags trimmed, compared ignoring case, reused with first saved spelling | BRD Module 4 | E02-S01, E03-S02, E05-S01, E07-S02 | yes |
| FR-17 | History row written before the current row changes; version numbers 1, 2, 3 with no gaps; history rows immutable | BRD Module 5 | E03-S04, E07-S01, E07-S04 | yes |
| FR-18 | List versions and view one version | BRD Module 5 | E07-S04 | yes |
| FR-19 | Review queue of unverified articles (id, title, technology, author, version, last updated) | BRD Module 6 | E08-S01 | yes |
| FR-20 | Set Verified / return to Unverified with a required note, by a reviewer who is not the author; verification record stored | BRD Module 6 | E08-S02 | yes |
| FR-21 | Keyword search (case-insensitive) across title, problem, environment, root cause, steps, solution text, snippet explanation, tags; result row columns (rating and encounter columns added by E09) | BRD Module 7 | E06-S01, E09-S01, E09-S02 | yes |
| FR-22 | Search filters: technology, tag, verification status; combined with AND | BRD Module 7 | E06-S02 | **BACKLOG** |
| FR-23 | Rate 1-5, one rating per user per article (replace on re-rate), author excluded, average to one decimal, no average when unrated | BRD Module 8 | E09-S01 | **BACKLOG** |
| FR-24 | Log 'I encountered this', at most once per user, article and calendar day | BRD Module 9 | E09-S02 | **BACKLOG** |
| FR-25 | Frequent problems list: count >= 1, count desc then title, optional technology filter | BRD Module 9 | E09-S03 | **BACKLOG** |
| FR-26 | Contributors: editor added once when not the author; author never changes | BRD Module 10 | E03-S04, E07-S03 | yes |
| FR-27 | Knowledge-base summary: totals, verified/unverified, count by technology, top 5 by encounters (REVIEWER, ADMIN) | BRD Module 11, IC-4 | E10-S06 | **BACKLOG** |
| FR-28 | Load demo data: users (initial delivery), then categories and fictional articles with solutions, snippets, ratings, encounters with relative dates (E11-S02); a repeat load is refused | BRD Module 12, Q13 | E11-S01, E11-S02 | yes |
| FR-29 | Create the SQLite database and tables on start if missing; data persists across restarts | BRD Section 5, UC-01, UC-42 | E02-S02, E11-S03, E12-S02 | yes |
| FR-30 | ADMIN views all users | IC-2 | E10-S01 | yes |
| FR-31 | ADMIN changes a user's role; own role change refused; last active ADMIN cannot be demoted | IC-2, Q7 | E10-S02 | yes |
| FR-32 | ADMIN activates / deactivates accounts; own deactivation refused; last active ADMIN cannot be deactivated | IC-2, IC-3, Q7 | E10-S03 | yes |
| FR-33 | ADMIN views all articles; ADMIN has no developer or reviewer permissions (no create, edit, rate, log encounter or verify) | IC-2, Q3 | E04-S03, E10-S04 | yes |
| FR-34 | Schema: foreign keys enforced; CHECK on role, verification status, score; composite unique constraints | BRD Section 10, IC-5 | E02-S02 | yes |
| FR-35 | Exit closes the application without leaving a half-written record | BRD Section 5, UC-09 | E11-S03 | yes |
| FR-L2-01 | Level 2: similar-article warning on create (does not block save) | BRD Section 12 | E13-S01 | **BACKLOG** (Level 2) |
| FR-L2-02 | Level 2: stale verified articles list for reviewers (STALE_AFTER_DAYS) | BRD Section 12 | E13-S02 | **BACKLOG** (Level 2) |
| FR-L2-03 | Level 2: export one article to a UTF-8 text file | BRD Section 12 | E13-S03 | **BACKLOG** (Level 2) |

### Business rules

| ID | Requirement | Source | Stories | Delivered in week |
|---|---|---|---|---|
| BR-01 | Article saved only with title, category, problem, steps and at least one solution | BRD | E02-S01, E05-S01 | yes |
| BR-02 | New article is Unverified, version 1, author = signed-in user | BRD | E03-S03, E05-S01 | yes |
| BR-03 | Only a reviewer who is not the author may change verification status; note required | BRD | E08-S02 | yes |
| BR-04 | Any saved change to body, solution or snippet writes history, increments version, sets Unverified | BRD | E07-S01, E07-S02 | yes |
| BR-05 | History insert and content update commit or roll back together | BRD | E03-S01, E03-S04, E07-S01, E07-S02, E07-S03, E11-S03 | yes |
| BR-06 | Author id never changes; other editors become contributors | BRD | E03-S04, E07-S01, E07-S02, E07-S03 | yes |
| BR-07 | One rating per user per article; author cannot rate; score 1-5 | BRD | E09-S01 | **BACKLOG** |
| BR-08 | Encounter stored at most once per user, per article, per day | BRD | E09-S02 | **BACKLOG** |
| BR-09 | Category and tag names unique after trim and case folding | BRD | E02-S01, E02-S02, E03-S02, E05-S01, E10-S05 | yes |
| BR-10 | Passwords stored as hashes; no secret fields; demo data contains no secrets | BRD | E04-S01, E05-S01, E11-S01, E11-S02, E11-S03 | yes |
| BR-11 | Search requires a keyword or at least one filter | BRD | E06-S01, E06-S02 | yes |
| BR-12 | Frequent-problem row = article with >= 1 encounter, ranked by count desc | BRD | E09-S03 | **BACKLOG** |

### Use cases

| ID | Requirement | Source | Stories | Delivered in week |
|---|---|---|---|---|
| UC-01 | Start the application | BRD | E02-S02, E04-S03 | yes |
| UC-02 | Register | BRD | E04-S01 | yes |
| UC-03 | Invalid or duplicate registration | BRD | E04-S01 | yes |
| UC-04 | Developer sign in | BRD | E04-S02, E04-S03 | yes |
| UC-05 | Reviewer sign in | BRD | E04-S02, E04-S03 | yes |
| UC-06 | Sign in with a bad password | BRD | E04-S02 | yes |
| UC-07 | Load demo data | BRD | E11-S01, E11-S02, E12-S02 | yes |
| UC-08 | Sign out | BRD | E04-S02 | yes |
| UC-09 | Exit while signed in | BRD | E11-S03 | yes |
| UC-10 | Add a technology category | BRD | E10-S05 | **BACKLOG** |
| UC-11 | Open the knowledge-base summary | BRD | E10-S06 | **BACKLOG** |
| UC-12 | Create a knowledge article | BRD | E05-S01 | yes |
| UC-13 | Save an incomplete article | BRD | E05-S01 | yes |
| UC-14 | Reuse a tag | BRD | E05-S01 | yes |
| UC-15 | See my articles | BRD | E05-S03 | **BACKLOG** |
| UC-16 | Open an article by id | BRD | E05-S02 | yes |
| UC-17 | Open a missing id | BRD | E05-S02, E11-S03 | yes |
| UC-18 | Read an unverified article | BRD | E05-S02 | yes |
| UC-19 | Read a verified article | BRD | E08-S02 | yes |
| UC-20 | Open an article nobody has rated | BRD | E09-S01 | **BACKLOG** |
| UC-21 | Edit an article | BRD | E07-S01, E07-S02 | yes |
| UC-22 | Edit a verified article | BRD | E07-S01 | yes |
| UC-23 | Read an older version | BRD | E07-S04 | yes |
| UC-24 | Contribute to someone else's article | BRD | E07-S02, E07-S03 | yes |
| UC-25 | Edit your own article again | BRD | E07-S03 | yes |
| UC-26 | Search by keyword | BRD | E06-S01 | yes |
| UC-27 | Browse by a single filter | BRD | E06-S02 | **BACKLOG** |
| UC-28 | Combine keyword and filters | BRD | E06-S02 | **BACKLOG** |
| UC-29 | Search with nothing entered | BRD | E06-S01 | yes |
| UC-30 | Work the review queue | BRD | E08-S01 | yes |
| UC-31 | Verify someone else's article | BRD | E08-S02 | yes |
| UC-32 | Return an article to unverified | BRD | E08-S02 | yes |
| UC-33 | Verify your own article | BRD | E08-S02 | yes |
| UC-34 | Change status without a note | BRD | E08-S02 | yes |
| UC-35 | Rate an article | BRD | E09-S01 | **BACKLOG** |
| UC-36 | Change your rating | BRD | E09-S01 | **BACKLOG** |
| UC-37 | Rate your own article | BRD | E09-S01 | **BACKLOG** |
| UC-38 | Enter a score outside 1 to 5 | BRD | E09-S01 | **BACKLOG** |
| UC-39 | Log an encounter | BRD | E09-S02 | **BACKLOG** |
| UC-40 | Log the same encounter again today | BRD | E09-S02 | **BACKLOG** |
| UC-41 | See frequent problems | BRD | E09-S03 | **BACKLOG** |
| UC-42 | Use the hub after a restart | BRD | E11-S03, E12-S02 | yes |

### Coverage result

- Requirements without a story: none.
- Requirements covered only by backlog stories: FR-11, FR-15, FR-22, FR-23, FR-24, FR-25, FR-27, FR-L2-01, FR-L2-02, FR-L2-03, BR-07, BR-08, BR-12, UC-10, UC-11, UC-15, UC-20, UC-27, UC-28, UC-35, UC-36, UC-37, UC-38, UC-39, UC-40, UC-41.
- BR-07 and BR-08 are also enforced by schema constraints delivered in the week (E02-S02), but their service-level behaviour ships with E09.
- FR-09 and FR-21 are delivered in the week without the rating and encounter values on the article view and search rows; E09-S01 (ratings) and E09-S02 (encounters) complete them.
- FR-28 and UC-07 are delivered in the week for demo users (E11-S01). Demo articles, ratings and encounters are E11-S02 (backlog), so verification testing in the week uses articles created by a Developer.
- Confirmed decisions are traced through: Q3 in FR-33 and the ADMIN-refusal criteria; Q4 in FR-15 and E10-S05; Q7 in FR-31, FR-32, E10-S02, E10-S03 and E12-S02; Q11 in E07-S01; Q13 in FR-28, E11-S01 and E11-S02.
- BRD Section 13 item 12 (unit tests for version increment, verification permission, self-rating rejection, second same-day encounter, tag normalisation): version increment E07-S01, verification permission E02-S01 and E08-S02, self-rating `Article.canBeRatedBy` E02-S01 (service level E09-S01), same-day encounter by constraint in E02-S02 `SchemaIT` (service level E09-S02), tag normalisation E02-S01 and E05-S01.

## 7. Risks and suggested order of attack

| # | Risk | Why it is risky | Mitigation | Start with |
|---|---|---|---|---|
| 1 | Transactional edit with version snapshot (BR-04, BR-05, BR-06) | Four writes across three tables on a shared connection; a missed rollback or early commit leaves a new version without history, or history without the edit. Snapshot format and version numbering are ambiguous in the inputs (Q8, Q9). | Build and prove `JdbcTransactionManager` rollback and nested-join behaviour on Day 2, before any feature uses it. Put every revision through one `ArticleRevisionWriter`. Force a failure in `EditTransactionIT`. | E03-S04, then E07-S01 first thing Day 4 |
| 2 | Schema correctness (12 tables, FKs, CHECKs, NOCASE uniques) | SQLite turns foreign keys off per connection by default; `COLLATE NOCASE` and composite uniques are easy to miss; every repository depends on the schema, so a late change ripples everywhere. | `SchemaIT` on Day 1 tests each constraint with a direct insert; PRAGMA set in `ConnectionProvider`; schema frozen at end of Day 1. | E02-S02 |
| 3 | Three-role permission model | IC-1/IC-2 change the BRD, and ADMIN is administration-only (Q3) with last-admin protection (Q7). Checks scattered across menus would break the "rules in services" constraint and leave gaps. | One `AccessPolicy` called by services, with a matrix test of every role against every protected action; menus chosen by `MainMenuFactory`. | E04-S03 |
| 4 | Keyword search across several tables | LEFT JOINs to solutions, snippets and tags multiply rows; aggregates (avg rating, counts) get inflated by joins; LIKE wildcards in user input; case folding. | DISTINCT article ids, aggregates in correlated subqueries, `LikePattern` escaping, `SearchIT` covering each of the 8 fields and the duplicate-row case. | E06-S01 |
| 5 | Human review capacity (25 h) | The agent produces code faster than one person can review it. Unreviewed code, or SHOULD stories started late, lead to a broken demo on Day 5. | MUST-only schedule with buffer; one story in flight; SHOULD/COULD stories moved to the future backlog; Day 5 afternoon reserved for integration, README and demo. | Schedule in section 1A |

Also watched (backlog): the encounter once-per-day rule (E09-S02) depends on time zone and date handling. It uses an injected `Clock` and the unique constraint (article_id, user_id, encountered_on) already delivered in E02-S02.

**Order of attack:** E02-S02 (schema) -> E03-S04 (transactions) -> E04-S03 (access policy) -> E06-S01 (search) -> E07-S01 (transactional edit). Each is scheduled at the earliest point its dependencies allow.

## 8. Tracker export

File: `DevConnect_Tracker_Export.csv` (UTF-8, every field quoted, multi-line fields allowed). 13 epics, 39 stories, 336 tasks (13 of them Clean Code checkpoints), 107 story points in total (75 MUST).

Columns: Type, ID, Parent ID, Title, Description, Acceptance Criteria, Story Points, Priority, Phase, Labels.

- Epic rows: Parent ID empty; Story Points = sum of the epic's stories.
- Story rows: Parent ID = epic; Description holds the user story, agent/human split, effort, dependencies, schedule and traceability; Acceptance Criteria are numbered Given/When/Then lines.
- Task rows: Parent ID = story (or epic for Clean Code checkpoints); Labels give the kind (`impl`, `test`, `git`, `clean-code`, `human-review`), owner and schedule (`day-N`, `backlog`, `level-2`). Filter on `day-1` to `day-5` for the initial delivery.
- Jira: map Type to Issue Type, Parent ID to Parent (or Epic Link for stories), Story Points to the story-points field; labels are space-separated. Azure DevOps: map Type to Work Item Type and Parent ID to Parent. GitHub Projects: import Title, Description, Labels and Priority as fields.
