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

The application prints the entry menu stub. Type `Exit` to leave.

## Test
```bash
mvn test
```

Use `mvn clean verify` to run both unit tests (`*Test`) and integration tests (`*IT`).

## Key Files
- `Docs/DECISION_LOG.md` — Critical decisions and trade-offs
- `Docs/Architecture/` — Class and DB diagrams

## Status
Maven skeleton, console I/O boundary, and exception hierarchy are in place. Feature menus, persistence, and authentication will be added in later stories.
