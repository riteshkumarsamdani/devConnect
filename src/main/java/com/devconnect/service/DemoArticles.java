package com.devconnect.service;

import com.devconnect.dto.ArticleDraft;
import com.devconnect.dto.ArticleEdit;
import com.devconnect.dto.SnippetDraft;
import com.devconnect.dto.SolutionDraft;
import java.util.ArrayList;
import java.util.List;

/**
 * Fictional sample articles loaded with the demo users.
 * Category names match the seeded technology list and are resolved at load time.
 */
final class DemoArticles {

    private DemoArticles() {
    }

    static List<DemoArticleSeed> all() {
        return List.of(sqlDeadlock(), cppLinkOrder(), javaJni(), gitDetachedHead());
    }

    static List<String> allTextValues() {
        List<String> values = new ArrayList<>();
        for (DemoArticleSeed seed : all()) {
            addDraftText(values, seed.draft());
            addEditText(values, seed);
            addText(values, seed.verificationNote());
        }
        return List.copyOf(values);
    }

    private static DemoArticleSeed sqlDeadlock() {
        ArticleDraft draft = new ArticleDraft(
                "Nightly SQL batch deadlock on parent and child rows",
                null,
                "The 01:00 parent-update job and child-update job both commit, then stall until lock timeout.",
                "PostgreSQL 16 on Linux, two systemd timers, default READ COMMITTED",
                "The parent-first job and the child-first job take row locks in opposite order.",
                "Run both jobs together, capture the waiting backends, then lock parent rows before child rows.",
                List.of("sql", "deadlock", "batch"),
                List.of(
                        new SolutionDraft(
                                "Lock parent rows before child rows",
                                "Use one lock order in every job and keep each transaction short.",
                                List.of(
                                        new SnippetDraft(
                                                "SQL",
                                                "BEGIN; SELECT id FROM parent WHERE id = 42 FOR UPDATE; "
                                                        + "UPDATE child SET status = 'DONE' WHERE parent_id = 42; COMMIT;",
                                                "Hold the parent row lock before touching child rows."),
                                        new SnippetDraft(
                                                "SQL",
                                                "SELECT pid, wait_event_type FROM pg_stat_activity "
                                                        + "WHERE wait_event_type = 'Lock';",
                                                "Confirm both jobs are waiting on row locks, not I/O."))),
                        new SolutionDraft(
                                "Retry the timed-out job after the winner commits",
                                "Rerun the parent-first transaction once the other job has finished.",
                                List.of(new SnippetDraft(
                                        "SQL",
                                        "SELECT pid, state, query FROM pg_stat_activity WHERE state <> 'idle';",
                                        "Check that the deadlock victim is gone before retrying.")))));
        return new DemoArticleSeed(
                "SQL",
                "alice",
                draft,
                null,
                null,
                null,
                "rita",
                "Reproduced the deadlock and confirmed the parent-first lock order.",
                List.of(new RatingSeed("bob", 5)),
                List.of(
                        new EncounterSeed("alice", 5),
                        new EncounterSeed("bob", 3),
                        new EncounterSeed("rita", 1),
                        new EncounterSeed("bob", 1)));
    }

    private static DemoArticleSeed cppLinkOrder() {
        ArticleDraft draft = new ArticleDraft(
                "C++ static library link order leaves undefined references",
                null,
                "The final g++ link reports undefined references even though libui.a and libcore.a are present.",
                "CMake 3.28, g++ 13, GNU ld, static archives libui.a and libcore.a",
                "GNU ld scans static archives left to right once and does not rescan an earlier archive.",
                "Rebuild with a verbose link line, then list the archive that needs symbols before the one that defines them.",
                List.of("c++", "linker", "cmake"),
                List.of(
                        new SolutionDraft(
                                "Order static libraries from dependents to dependencies",
                                "List the archive that needs symbols before the archive that provides them.",
                                List.of(
                                        new SnippetDraft(
                                                "CMake",
                                                "target_link_libraries(app PRIVATE ui core)",
                                                "ui depends on core, so core comes last."),
                                        new SnippetDraft(
                                                "bash",
                                                "g++ main.o -lui -lcore",
                                                "The same left-to-right order applies on a direct g++ link."))),
                        new SolutionDraft(
                                "Wrap cyclic archives in a start-group pair",
                                "Use this only when two static archives refer to each other.",
                                List.of(new SnippetDraft(
                                        "bash",
                                        "g++ main.o -Wl,--start-group -lui -lcore -Wl,--end-group",
                                        "The group lets GNU ld rescan the archives until symbols resolve.")))));
        ArticleEdit edit = new ArticleEdit(
                "C++ static library link order leaves undefined references",
                "The final g++ link reports undefined references even though libui.a and libcore.a are present.",
                "CMake 3.28, g++ 13, GNU ld, static archives libui.a and libcore.a",
                "GNU ld scans static archives left to right once and does not rescan an earlier archive.",
                "Place dependents before dependencies, and wrap cyclic archives in a start-group/end-group pair.");
        return new DemoArticleSeed(
                "C++",
                "alice",
                draft,
                "bob",
                edit,
                "Add the start-group workaround for cyclic static archives.",
                null,
                null,
                List.of(),
                List.of(new EncounterSeed("bob", 2), new EncounterSeed("alice", 4)));
    }

    private static DemoArticleSeed javaJni() {
        ArticleDraft draft = new ArticleDraft(
                "Java JNI UnsatisfiedLinkError for a native library",
                null,
                "The JVM throws UnsatisfiedLinkError on the first native call even though libcodec.so is on disk.",
                "JDK 21, Linux x86_64, shared library /opt/app/lib/libcodec.so",
                "java.library.path does not include the directory that contains the matching shared library.",
                "Confirm the mapped file name and architecture, add that directory to java.library.path, then reload.",
                List.of("java", "jni", "native"),
                List.of(
                        new SolutionDraft(
                                "Point java.library.path at the shared library directory",
                                "Load the library after the process can see the matching architecture build.",
                                List.of(
                                        new SnippetDraft(
                                                "Java",
                                                "java -Djava.library.path=/opt/app/lib -jar app.jar",
                                                "The directory must contain libcodec.so for this architecture."),
                                        new SnippetDraft(
                                                "bash",
                                                "ldd /opt/app/lib/libcodec.so",
                                                "Missing dependent .so files also surface as UnsatisfiedLinkError."))),
                        new SolutionDraft(
                                "Load the library by absolute path during startup",
                                "Use this when the process cannot change java.library.path.",
                                List.of(new SnippetDraft(
                                        "Java",
                                        "System.load(\"/opt/app/lib/libcodec.so\");",
                                        "Call load before the first native method invocation.")))));
        return new DemoArticleSeed(
                "Java",
                "bob",
                draft,
                null,
                null,
                null,
                "rita",
                "Loaded the matching shared library and the native call succeeded.",
                List.of(new RatingSeed("alice", 4), new RatingSeed("rita", 5)),
                List.of(new EncounterSeed("alice", 3)));
    }

    private static DemoArticleSeed gitDetachedHead() {
        ArticleDraft draft = new ArticleDraft(
                "Recover work after a Git detached HEAD checkout",
                null,
                "A checkout of a commit id left HEAD detached, and later commits are hard to find after switching away.",
                "Git 2.43, local clone, no uncommitted changes required",
                "Detached HEAD moved forward without a branch or tag pointing at the new commits.",
                "Inspect the reflog, create a branch at the lost commit, then switch to that branch.",
                List.of("git", "detached-head", "recovery"),
                List.of(
                        new SolutionDraft(
                                "Create a branch from the detached commit",
                                "Use the reflog to find the commit, then attach a branch before switching away.",
                                List.of(
                                        new SnippetDraft(
                                                "bash",
                                                "git reflog",
                                                "Find the commit that was current before HEAD moved."),
                                        new SnippetDraft(
                                                "bash",
                                                "git switch -c recovered-work HEAD@{1}",
                                                "Name the branch before leaving the detached commit."))),
                        new SolutionDraft(
                                "Recover from the commit id if the reflog entry is known",
                                "Create the branch directly on the lost commit instead of guessing from HEAD.",
                                List.of(new SnippetDraft(
                                        "bash",
                                        "git branch recovered-work 9f3c2ab",
                                        "Replace the example id with the commit shown by git reflog.")))));
        return new DemoArticleSeed(
                "Git",
                "alice",
                draft,
                null,
                null,
                null,
                null,
                null,
                List.of(),
                List.of());
    }

    private static void addDraftText(List<String> values, ArticleDraft draft) {
        addText(values, draft.title());
        addText(values, draft.problemDescription());
        addText(values, draft.environment());
        addText(values, draft.rootCause());
        addText(values, draft.troubleshootingSteps());
        for (String tag : draft.tags()) {
            addText(values, tag);
        }
        for (SolutionDraft solution : draft.solutions()) {
            addText(values, solution.title());
            addText(values, solution.explanation());
            for (SnippetDraft snippet : solution.snippets()) {
                addText(values, snippet.language());
                addText(values, snippet.codeText());
                addText(values, snippet.explanation());
            }
        }
    }

    private static void addEditText(List<String> values, DemoArticleSeed seed) {
        if (seed.edit() == null) {
            return;
        }
        addText(values, seed.edit().title());
        addText(values, seed.edit().problemDescription());
        addText(values, seed.edit().environment());
        addText(values, seed.edit().rootCause());
        addText(values, seed.edit().troubleshootingSteps());
        addText(values, seed.editChangeNote());
    }

    private static void addText(List<String> values, String value) {
        if (value != null && !value.isBlank()) {
            values.add(value);
        }
    }

    record DemoArticleSeed(
            String categoryName,
            String authorUsername,
            ArticleDraft draft,
            String editorUsername,
            ArticleEdit edit,
            String editChangeNote,
            String verifierUsername,
            String verificationNote,
            List<RatingSeed> ratings,
            List<EncounterSeed> encounters) {

        DemoArticleSeed {
            ratings = ratings == null ? List.of() : List.copyOf(ratings);
            encounters = encounters == null ? List.of() : List.copyOf(encounters);
        }
    }

    record RatingSeed(String raterUsername, int score) {
    }

    record EncounterSeed(String username, int daysAgo) {
    }
}
