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
3. Search for `starvation` (`1`), open article 5 (`3`), then sign out (`6`).
4. Sign in as `rita`, create her own article (`2`), confirm self-verification of article 6 is refused (`7`), verify article 5 with a note, then sign out (`10`).
5. Sign in as `bob` and open article 5 (`3`) to confirm it is Verified.
6. Edit article 5 to version 2 (`1` then `1`), view the version 1 snapshot (`2`), then sign out (`6`).
7. Sign in as `admin`, change `cara` (user 5) to REVIEWER (`2`), deactivate her (`3`), then reactivate her (`3`).
8. Try to deactivate `admin` (user 1) and confirm it is refused, then sign out (`7`) and exit (`4`).

## Test
```bash
mvn test
```

Use `mvn clean verify` to run both unit tests (`*Test`) and integration tests (`*IT`).

## Key Files
- `Docs/DECISION_LOG.md` — Critical decisions and trade-offs
- `Docs/Architecture/` — Class and DB diagrams

## Status
All MVP epics, backlog features, error handling, restart persistence, and the end-to-end `DemoWorkflowIT` acceptance test are complete (`v1.0-mvp`).
