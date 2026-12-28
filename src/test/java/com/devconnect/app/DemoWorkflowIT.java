package com.devconnect.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.cli.ScriptedConsoleIO;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.ArticleDetails;
import com.devconnect.infra.ConnectionProvider;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DemoWorkflowIT {

    private static final String SELF_VERIFICATION_REFUSED = "You cannot verify your own article";
    private static final String OWN_DEACTIVATION_REFUSED = "You cannot deactivate your own account";
    private static final String ORIGINAL_TITLE = "PostgreSQL pool starvation during peak load";
    private static final String EDITED_TITLE = "PostgreSQL pool starvation under burst traffic";
    private static final String VERIFICATION_NOTE = "Reproduced timeout and confirmed the fix.";
    private static final String CARA_PASSWORD = "cara-demo-123";
    private static final String ADMIN_PASSWORD = "admin-demo-123";
    private static final String RITA_PASSWORD = "rita-demo-123";
    private static final String BOB_PASSWORD = "bob-demo-123";

    @TempDir
    Path tempDirectory;

    @Test
    void fullEightStepMvpWorkflowPassesEndToEndAndPersistsAcrossRestart() {
        Path dbFile = tempDirectory.resolve("demo-workflow.db");

        try (AppContext firstSession = new AppContext(new ConnectionProvider(dbFile))) {
            firstSession.initialize();
            ScriptedConsoleIO console = new ScriptedConsoleIO(mvpWorkflowInputs());
            new ConsoleApp(
                    console,
                    firstSession.authService(),
                    firstSession.demoDataService(),
                    firstSession.session(),
                    firstSession.mainMenuFactory(console))
                    .run();
            assertConsoleWorkflow(console.capturedOutput());
        }

        try (AppContext secondSession = new AppContext(new ConnectionProvider(dbFile))) {
            secondSession.initialize();
            assertPersistedState(secondSession);
        }
    }

    private static void assertConsoleWorkflow(String printed) {
        assertTrue(printed.contains("Demo users loaded: admin, rita, alice, bob."));
        assertTrue(printed.contains("Article saved. Id: 5"));
        assertTrue(printed.contains(ORIGINAL_TITLE));
        assertTrue(printed.contains(SELF_VERIFICATION_REFUSED));
        assertTrue(printed.contains("Article 5 marked VERIFIED."));
        assertTrue(printed.contains("Status: VERIFIED"));
        assertTrue(printed.contains("Article updated. Version: 2"));
        assertTrue(printed.contains("Version 1"));
        assertTrue(printed.contains("Role updated: cara is now REVIEWER."));
        assertTrue(printed.contains("Account updated: cara is now Deactivated."));
        assertTrue(printed.contains("Account updated: cara is now Active."));
        assertTrue(printed.contains(OWN_DEACTIVATION_REFUSED));
        assertTrue(printed.contains("Goodbye."));
        assertFalse(printed.contains(CARA_PASSWORD));
        assertFalse(printed.contains(ADMIN_PASSWORD));
        assertFalse(printed.contains(RITA_PASSWORD));
        assertFalse(printed.contains(BOB_PASSWORD));
        assertFalse(printed.contains("stored-hash-"));
        assertFalse(printed.contains("SELECT "));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    private static void assertPersistedState(AppContext context) {
        User cara = context.users().findByUsername("cara").orElseThrow();
        assertEquals(Role.REVIEWER, cara.role());
        assertTrue(cara.active());

        User admin = context.users().findByUsername("admin").orElseThrow();
        assertEquals(Role.ADMIN, admin.role());
        assertTrue(admin.active());
        assertEquals(1, context.users().countActiveAdmins());

        User bob = context.users().findByUsername("bob").orElseThrow();
        ArticleDetails details = context.articleService().getArticleDetails(bob, 5);
        assertEquals(EDITED_TITLE, details.article().title());
        assertEquals(2, details.article().currentVersion());
        assertEquals(VerificationStatus.UNVERIFIED, details.article().status());
        assertTrue(details.contributorNames().contains("Bob Dev"));
        assertTrue(details.latestVerification().isPresent());
        assertEquals(VERIFICATION_NOTE, details.latestVerification().orElseThrow().note());
        assertTrue(context.articleService().getVersion(bob, 5, 1).snapshot().contains(ORIGINAL_TITLE));

        User rita = context.users().findByUsername("rita").orElseThrow();
        assertEquals(
                VerificationStatus.UNVERIFIED,
                context.articleService().getArticleDetails(rita, 6).article().status());
    }

    private static String[] mvpWorkflowInputs() {
        return new String[] {
            "3",
            "2",
            "Cara Dev",
            "cara",
            "cara@devconnect.local",
            CARA_PASSWORD,
            CARA_PASSWORD,
            "1",
            "cara",
            CARA_PASSWORD,
            "2",
            ORIGINAL_TITLE,
            "8",
            "API threads stall waiting for database connections during burst traffic.",
            "JDK 21, PostgreSQL 16",
            "Long transactions hold pooled connections during remote calls.",
            "Log active connections, move remote calls outside transactions, and cap wait time.",
            "pool",
            "postgres",
            "",
            "Move remote calls out of database transactions",
            "Fetch external data before opening the transaction so locks stay brief.",
            "y",
            "SQL",
            "SET statement_timeout = '5s';",
            "END",
            "Fail slow queries before they exhaust the pool.",
            "n",
            "n",
            "1",
            "starvation",
            "",
            "",
            "",
            "",
            "3",
            "5",
            "5",
            "7",
            "1",
            "rita",
            RITA_PASSWORD,
            "2",
            "Rita own draft for self-verify check",
            "8",
            "Sample problem created by the reviewer.",
            "",
            "",
            "Inspect and verify only with a peer.",
            "",
            "Ask a peer to review",
            "Authors cannot approve their own write-up.",
            "n",
            "n",
            "7",
            "6",
            "1",
            "Trying to approve my own article",
            "7",
            "5",
            "1",
            VERIFICATION_NOTE,
            "n",
            "11",
            "1",
            "bob",
            BOB_PASSWORD,
            "3",
            "5",
            "1",
            "1",
            EDITED_TITLE,
            "",
            "",
            "",
            "",
            "Clarified the title wording",
            "6",
            "2",
            "1",
            "0",
            "5",
            "7",
            "1",
            "admin",
            ADMIN_PASSWORD,
            "2",
            "5",
            "2",
            "3",
            "5",
            "y",
            "3",
            "5",
            "y",
            "3",
            "1",
            "y",
            "9",
            "4"
        };
    }
}
