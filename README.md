# devConnect

DevConnect – Internal Engineering Knowledge & Troubleshooting Platform

A Java 21 OOP CLI application backed by SQLite (JDBC) for storing, categorizing, reviewing, and searching engineering troubleshooting articles. Focused on Clean Code (Chapters 1–10) and simple layered design.

## Tech Stack
- Java 21
- Maven
- SQLite (JDBC)
- JUnit 5

## Prerequisites
- JDK 21
- Maven 3.9 or later

## Build
```bash
mvn clean verify
```

This compiles the project, runs unit and integration tests, and produces `target/devconnect.jar`.

## Run
```bash
java -jar target/devconnect.jar
```

DevConnect creates `devconnect.db` in the working directory on first launch and keeps your data across restarts. Choose `3. Load demo data` from the entry menu on a fresh database to seed the demo accounts and four sample articles (with edits, verifications, ratings, and encounters).

## Demo Accounts
| Username | Password | Role | Name |
|---|---|---|---|
| admin | admin-demo-123 | ADMIN | Ada Admin |
| rita | rita-demo-123 | REVIEWER | Rita Reviewer |
| alice | alice-demo-123 | DEVELOPER | Alice Dev |
| bob | bob-demo-123 | DEVELOPER | Bob Dev |

## Demo Walkthrough
1. Load demo data (`3`), then register and sign in as developer `cara`.
2. Create a SQL article with one solution and one snippet (`2`); it is saved as article 5.
3. Search for `starvation` (`1`), open article 5 from the result list, then sign out (`7`).
4. Sign in as `rita`, create her own article (`2`), confirm self-verification of article 6 is refused (`7`), verify article 5 with a note, then sign out (`11`).
5. Sign in as `bob` and open article 5 (`3`) to confirm it is Verified.
6. Edit article 5 to version 2 (`1` then `1`), view the version 1 snapshot (`2`), then sign out (`7`).
7. Sign in as `admin`, change `cara` (user 5) to REVIEWER (`2`), deactivate her (`3`), then reactivate her (`3`). The user list is shown before each of those prompts.
8. Try to deactivate `admin` (user 1) and confirm it is refused, then sign out (`9`) and exit (`4`).

## Console UX
Registration checks email format (domains such as `.local`, `.co.in`, and `.org` are accepted) and asks for `Confirm password (hidden): `. Invalid register fields are re-prompted immediately. `/cancel` or `/back` returns to the menu from create, edit, verify, password change, password reset, article-list, search, open-article id and rating, version history, frequently encountered problems, register name/username/email, sign-in username and password, and category prompts. `Create article` re-prompts blank required fields immediately and collects multi-line snippets until `END` on its own line. Snippet leading indentation is kept. After `Search`, `My articles`, `Review queue`, or `Frequently encountered problems`, choose an id from the printed list. The frequent-problems table includes an `ID` column. The review queue omits the signed-in reviewer's own unverified articles. New version snapshots include the technology and tags. Changing a password refuses a new password that matches the current one. Console tables are aligned, with titles and change notes truncated at 60 characters. Technology categories are numbered `1..N`, including rename. Version history adds a live row `Current | - | Latest live version`. After a verification decision, the flow asks `Verify another? (y/n): `.

Signed-in menus:
- Developer: `6. Change password`, `7. Sign out`
- Reviewer: `10. Change password`, `11. Sign out`
- Admin: `7. Reset user password`, `8. Change password`, `9. Sign out`

## Test
```bash
mvn test
```

Use `mvn clean verify` to run both unit tests (`*Test`) and integration tests (`*IT`). The latest `mvn clean verify` run passed 743 unit tests and 249 integration tests (0 failures, 0 errors, 0 skipped).

## Key Files
- `Docs/DECISION_LOG.md` — Critical decisions and trade-offs
- `Docs/Architecture/` — Class and DB diagrams

## Status
v1.1 includes the MVP, console UX, password change and admin password reset, and the post-v1.1 cleanup fixes.
