package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.ArticleVersion;
import com.devconnect.domain.CodeSnippet;
import com.devconnect.domain.Role;
import com.devconnect.domain.Solution;
import com.devconnect.domain.Tag;
import com.devconnect.domain.User;
import com.devconnect.domain.Verification;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.AdminArticleItem;
import com.devconnect.dto.ArticleDetails;
import com.devconnect.dto.ArticleEdit;
import com.devconnect.dto.AuthoredArticleItem;
import com.devconnect.dto.ReviewQueueItem;
import com.devconnect.dto.ArticleDraft;
import com.devconnect.dto.SnippetDraft;
import com.devconnect.dto.SolutionDraft;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.ArticleRepository;
import com.devconnect.repository.TagRepository;
import com.devconnect.repository.memory.ImmediateTransactionManager;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ArticleServiceTest {

    private ArticleCreationFixtures.WiredArticles wired;
    private User developer;
    private User reviewer;
    private User admin;

    @BeforeEach
    void setUp() {
        wired = ArticleCreationFixtures.wiredArticles();
        developer = ArticleCreationFixtures.user(1, "alice", Role.DEVELOPER);
        reviewer = ArticleCreationFixtures.user(2, "rita", Role.REVIEWER);
        admin = ArticleCreationFixtures.user(3, "ada", Role.ADMIN);
    }

    @Test
    void developerCanCreateAnUnverifiedVersionOneArticle() {
        Article saved = wired.service.createArticle(
                developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));

        assertEquals(1, saved.id());
        assertEquals(VerificationStatus.UNVERIFIED, saved.status());
        assertEquals(1, saved.currentVersion());
        assertEquals(developer, saved.author());
        assertEquals(1, saved.solutions().size());
        assertTrue(saved.solutions().getFirst().snippets().isEmpty());
    }

    @Test
    void reviewerCanCreateAnArticle() {
        Article saved = wired.service.createArticle(
                reviewer, ArticleCreationFixtures.completeDraft(wired.sql.id()));

        assertEquals(reviewer, saved.author());
        assertEquals(VerificationStatus.UNVERIFIED, saved.status());
    }

    @Test
    void adminIsRejected() {
        AuthorizationException exception = assertThrows(
                AuthorizationException.class,
                () -> wired.service.createArticle(admin, ArticleCreationFixtures.completeDraft(wired.sql.id())));

        assertEquals(AccessPolicy.AUTHOR_PERMISSION_REQUIRED, exception.getMessage());
        assertTrue(wired.articles.findAll().isEmpty());
    }

    @Test
    void nullActorIsRejected() {
        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> wired.service.createArticle(null, ArticleCreationFixtures.completeDraft(wired.sql.id())));

        assertEquals(AccessPolicy.USER_REQUIRED, exception.getMessage());
        assertTrue(wired.articles.findAll().isEmpty());
    }

    @Test
    void failedValidationDoesNotWriteTheArticleOrTags() {
        ArticleDraft draft = ArticleCreationFixtures.completeDraft(
                wired.sql.id(), List.of("deadlock"), List.of());
        ArticleService service = serviceThatFailsIfInsertRuns();

        ValidationException exception =
                assertThrows(ValidationException.class, () -> service.createArticle(developer, draft));

        assertEquals(ArticleValidator.SOLUTION_REQUIRED, exception.getMessage());
        assertTrue(wired.articles.findAll().isEmpty());
    }

    @Test
    void existingTagIsReusedWithoutChangingSpelling() {
        Tag existing = wired.tags.findOrCreate("deadlock");
        ArticleDraft draft = ArticleCreationFixtures.completeDraft(
                wired.sql.id(),
                List.of(" Deadlock "),
                List.of(ArticleCreationFixtures.solutionWithoutSnippets()));

        Article saved = wired.service.createArticle(developer, draft);

        assertEquals(1, saved.tags().size());
        assertEquals(existing.id(), saved.tags().getFirst().id());
        assertEquals("deadlock", saved.tags().getFirst().name());
        assertEquals(existing.id(), wired.tags.findOrCreate("DEADLOCK").id());
    }

    @Test
    void articleCanBeSavedWithTwoSnippets() {
        ArticleDraft draft = ArticleCreationFixtures.completeDraft(
                wired.sql.id(),
                List.of(),
                List.of(ArticleCreationFixtures.solutionWithSnippets(
                        ArticleCreationFixtures.snippet("SQL", "LOCK TABLE parent;"),
                        new SnippetDraft("SQL", "LOCK TABLE child;", "Then lock the child."))));

        Article saved = wired.service.createArticle(developer, draft);
        Solution solution = saved.solutions().getFirst();

        assertEquals(2, solution.snippets().size());
        assertEquals("LOCK TABLE parent;", solution.snippets().getFirst().codeText());
        assertEquals("LOCK TABLE child;", solution.snippets().get(1).codeText());
        assertTrue(solution.snippets().stream().allMatch(snippet -> snippet.id() > 0));
    }

    @Test
    void developerOpensExistingArticleAndReceivesFullDetails() {
        User savedDeveloper = wired.users.save(developer);
        User contributor = wired.users.save(ArticleCreationFixtures.user(4, "cara", Role.DEVELOPER));
        Article saved = wired.service.createArticle(
                savedDeveloper,
                ArticleCreationFixtures.completeDraft(
                        wired.sql.id(),
                        List.of("deadlock"),
                        List.of(ArticleCreationFixtures.solutionWithSnippets(
                                ArticleCreationFixtures.snippet("SQL", "LOCK TABLE parent;")))));
        wired.contributors.addIfAbsent(saved.id(), contributor.id());
        ArticleVersion history = wired.articleVersions.insert(historyRow(saved.id(), savedDeveloper));
        Verification verification = wired.verifications.insert(verificationRecord(saved.id(), reviewer));

        ArticleDetails details = wired.service.getArticleDetails(savedDeveloper, saved.id());

        assertEquals(saved.id(), details.article().id());
        assertEquals("Nightly batch deadlock", details.article().title());
        assertEquals("SQL", details.article().category().name());
        assertEquals("deadlock", details.article().tags().getFirst().name());
        assertEquals("Two updates wait on each other.", details.article().problemDescription());
        assertEquals("PostgreSQL 16", details.article().environment());
        assertEquals("Lock order differs between jobs.", details.article().rootCause());
        assertEquals("Lock the parent row first.", details.article().troubleshootingSteps());
        assertEquals(1, details.article().solutions().size());
        assertEquals(
                "LOCK TABLE parent;",
                details.article().solutions().getFirst().snippets().getFirst().codeText());
        assertEquals(savedDeveloper.fullName(), details.authorName());
        assertEquals(List.of(contributor.fullName()), details.contributorNames());
        assertEquals(verification.id(), details.latestVerification().orElseThrow().id());
        assertEquals(history.id(), details.versions().getFirst().id());
    }

    @Test
    void reviewerCanOpenAnArticle() {
        Article saved = wired.service.createArticle(
                developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));

        ArticleDetails details = wired.service.getArticleDetails(reviewer, saved.id());

        assertEquals(saved.id(), details.article().id());
        assertEquals(developer.fullName(), details.authorName());
    }

    @Test
    void articleWithoutVerificationReturnsEmptyVerificationAndVersions() {
        Article saved = wired.service.createArticle(
                developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));

        ArticleDetails details = wired.service.getArticleDetails(developer, saved.id());

        assertTrue(details.latestVerification().isEmpty());
        assertTrue(details.versions().isEmpty());
    }

    @Test
    void missingArticleIdIsRejected() {
        NotFoundException exception = assertThrows(
                NotFoundException.class, () -> wired.service.getArticleDetails(developer, 999));

        assertEquals("Article 999 was not found.", exception.getMessage());
    }

    @Test
    void readingAnUnverifiedArticleLeavesItsStatusUnverified() {
        Article saved = wired.service.createArticle(
                developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));

        wired.service.getArticleDetails(developer, saved.id());

        assertEquals(
                VerificationStatus.UNVERIFIED, wired.articles.findById(saved.id()).orElseThrow().status());
    }

    @Test
    void adminCannotOpenAnArticle() {
        Article saved = wired.service.createArticle(
                developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));

        AuthorizationException exception = assertThrows(
                AuthorizationException.class, () -> wired.service.getArticleDetails(admin, saved.id()));

        assertEquals(AccessPolicy.AUTHOR_PERMISSION_REQUIRED, exception.getMessage());
    }

    @Test
    void nullActorCannotOpenAnArticle() {
        Article saved = wired.service.createArticle(
                developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));

        ValidationException exception = assertThrows(
                ValidationException.class, () -> wired.service.getArticleDetails(null, saved.id()));

        assertEquals(AccessPolicy.USER_REQUIRED, exception.getMessage());
    }

    @Test
    void editingVersionTwoSavesPreviousTextAndAdvancesTheArticleToVersionThree() {
        Article created = wired.service.createArticle(
                developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));
        Article versionTwo = wired.service.editArticle(
                developer, created.id(), editedTitle("First revision"), "Initial clarification");

        Article versionThree = wired.service.editArticle(
                reviewer, versionTwo.id(), editedTitle("Second revision"), "Second clarification");

        ArticleVersion history = wired.articleVersions.find(created.id(), 2).orElseThrow();
        assertEquals(3, versionThree.currentVersion());
        assertEquals("Second revision", versionThree.title());
        assertEquals(2, history.versionNumber());
        assertTrue(history.snapshot().contains("Title: First revision"));
        assertTrue(history.snapshot().contains("Two updates wait on each other."));
        assertTrue(history.snapshot().contains("Lock tables in a fixed order"));
        assertEquals(reviewer, history.editor());
        assertEquals("Second clarification", history.changeNote());
        assertEquals("Second revision", wired.articles.findById(created.id()).orElseThrow().title());
    }

    @Test
    void editingAVerifiedArticleResetsStatusAndKeepsThePreviousSnapshot() {
        Article saved = wired.service.createArticle(
                developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));
        markVerified(saved);

        Article edited = wired.service.editArticle(
                reviewer, saved.id(), editedTitle("Verified article edited"), "Needs another review");

        ArticleVersion history = wired.articleVersions.find(saved.id(), 1).orElseThrow();
        assertEquals(VerificationStatus.UNVERIFIED, edited.status());
        assertEquals(2, edited.currentVersion());
        assertTrue(history.snapshot().contains("Title: Nightly batch deadlock"));
        assertEquals("Nightly batch deadlock", history.snapshot().lines()
                .filter(line -> line.startsWith("Title: "))
                .findFirst()
                .orElseThrow()
                .substring("Title: ".length()));
    }

    @Test
    void blankChangeNoteIsRejectedWithoutWritingHistoryOrContent() {
        Article saved = wired.service.createArticle(
                developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> wired.service.editArticle(developer, saved.id(), editedTitle("Changed title"), "  "));

        assertEquals(ArticleService.CHANGE_NOTE_REQUIRED, exception.getMessage());
        assertTrue(wired.articleVersions.findByArticle(saved.id()).isEmpty());
        assertEquals("Nightly batch deadlock", wired.articles.findById(saved.id()).orElseThrow().title());
        assertEquals(1, wired.articles.findById(saved.id()).orElseThrow().currentVersion());
    }

    @Test
    void unchangedEditIsRejectedEvenWhenTheChangeNoteIsBlank() {
        Article saved = wired.service.createArticle(
                developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));
        ArticleEdit padded = new ArticleEdit(
                "  Nightly batch deadlock  ",
                "  Two updates wait on each other.  ",
                "  PostgreSQL 16  ",
                "  Lock order differs between jobs.  ",
                "  Lock the parent row first.  ");

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> wired.service.editArticle(developer, saved.id(), padded, ""));

        assertEquals(ArticleService.NO_CHANGES_MESSAGE, exception.getMessage());
        assertTrue(wired.articleVersions.findByArticle(saved.id()).isEmpty());
        assertEquals(1, wired.articles.findById(saved.id()).orElseThrow().currentVersion());
    }

    @Test
    void authorStaysUnchangedWhenADifferentEditorSavesAnEdit() {
        Article saved = wired.service.createArticle(
                developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));

        Article edited = wired.service.editArticle(
                reviewer, saved.id(), editedTitle("Reviewer rewrite"), "Added reviewer wording");

        assertEquals(developer, edited.author());
        assertEquals(developer.id(), wired.articles.findById(saved.id()).orElseThrow().author().id());
    }

    @Test
    void nonAuthorEditingTwiceIsRecordedOnceAndAuthorStaysUnchanged() {
        User savedDeveloper = wired.users.save(developer);
        User savedReviewer = wired.users.save(reviewer);
        Article saved = wired.service.createArticle(
                savedDeveloper, ArticleCreationFixtures.completeDraft(wired.sql.id()));

        wired.service.editArticle(
                savedReviewer, saved.id(), editedTitle("First reviewer rewrite"), "First clarification");
        wired.service.editArticle(
                savedReviewer, saved.id(), editedTitle("Second reviewer rewrite"), "Second clarification");
        ArticleDetails details = wired.service.getArticleDetails(savedDeveloper, saved.id());

        assertEquals(savedDeveloper.id(), details.article().author().id());
        assertEquals(List.of(savedReviewer.fullName()), details.contributorNames());
        assertEquals(1, wired.contributors.findByArticle(saved.id()).size());
    }

    @Test
    void authorEditingOwnArticleIsNotAddedToContributors() {
        User savedDeveloper = wired.users.save(developer);
        Article saved = wired.service.createArticle(
                savedDeveloper, ArticleCreationFixtures.completeDraft(wired.sql.id()));

        wired.service.editArticle(
                savedDeveloper, saved.id(), editedTitle("Author rewrite"), "Author clarification");
        ArticleDetails details = wired.service.getArticleDetails(savedDeveloper, saved.id());

        assertEquals(savedDeveloper.id(), details.article().author().id());
        assertTrue(details.contributorNames().isEmpty());
        assertTrue(wired.contributors.findByArticle(saved.id()).isEmpty());
    }

    @Test
    void rejectedNonAuthorEditDoesNotAddAContributor() {
        User savedDeveloper = wired.users.save(developer);
        User savedReviewer = wired.users.save(reviewer);
        Article saved = wired.service.createArticle(
                savedDeveloper, ArticleCreationFixtures.completeDraft(wired.sql.id()));

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> wired.service.editArticle(
                        savedReviewer, saved.id(), editedTitle("Reviewer rewrite"), "  "));
        ArticleDetails details = wired.service.getArticleDetails(savedDeveloper, saved.id());

        assertEquals(ArticleService.CHANGE_NOTE_REQUIRED, exception.getMessage());
        assertTrue(details.contributorNames().isEmpty());
        assertTrue(wired.contributors.findByArticle(saved.id()).isEmpty());
    }

    @Test
    void twoDifferentNonAuthorsAppearInFirstContributionOrder() {
        User savedDeveloper = wired.users.save(developer);
        User savedReviewer = wired.users.save(reviewer);
        User laterEditor = wired.users.save(ArticleCreationFixtures.user(4, "cara", Role.DEVELOPER));
        Article saved = wired.service.createArticle(
                savedDeveloper, ArticleCreationFixtures.completeDraft(wired.sql.id()));

        wired.service.editArticle(
                savedReviewer, saved.id(), editedTitle("Reviewer rewrite"), "Reviewer clarification");
        wired.service.editArticle(
                laterEditor, saved.id(), editedTitle("Second editor rewrite"), "Second editor clarification");
        ArticleDetails details = wired.service.getArticleDetails(savedDeveloper, saved.id());

        assertEquals(List.of(savedReviewer.fullName(), laterEditor.fullName()), details.contributorNames());
    }

    @Test
    void missingArticleIdCannotBeEdited() {
        NotFoundException exception = assertThrows(
                NotFoundException.class,
                () -> wired.service.editArticle(developer, 999, editedTitle("Missing"), "Note"));

        assertEquals("Article 999 was not found.", exception.getMessage());
    }

    @Test
    void adminCannotEditAnArticleBeforeAnyLookup() {
        AuthorizationException exception = assertThrows(
                AuthorizationException.class,
                () -> wired.service.editArticle(admin, 999, editedTitle("Admin rewrite"), "Note"));

        assertEquals(AccessPolicy.AUTHOR_PERMISSION_REQUIRED, exception.getMessage());
    }

    @Test
    void nullActorCannotEditAnArticle() {
        Article saved = wired.service.createArticle(
                developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> wired.service.editArticle(null, saved.id(), editedTitle("Changed title"), "Note"));

        assertEquals(AccessPolicy.USER_REQUIRED, exception.getMessage());
        assertTrue(wired.articleVersions.findByArticle(saved.id()).isEmpty());
    }

    @Test
    void nullEditCannotBeSaved() {
        Article saved = wired.service.createArticle(
                developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> wired.service.editArticle(developer, saved.id(), null, "Note"));

        assertEquals(ArticleService.EDIT_REQUIRED, exception.getMessage());
        assertTrue(wired.articleVersions.findByArticle(saved.id()).isEmpty());
    }

    @Test
    void listingVersionsAfterTwoEditsReturnsHistoryRowsOneAndTwoWithoutGaps() {
        Article original = createThreeVersionArticle();

        List<ArticleVersion> history = wired.service.listVersions(developer, original.id());
        Article current = wired.articles.findById(original.id()).orElseThrow();

        assertEquals(List.of(1, 2), history.stream().map(ArticleVersion::versionNumber).toList());
        assertEquals(3, current.currentVersion());
    }

    @Test
    void firstHistorySnapshotEqualsTheOriginalArticleText() {
        Article original = createThreeVersionArticle();

        ArticleVersion firstVersion = wired.service.getVersion(developer, original.id(), 1);

        assertEquals(ArticleSnapshotFormatter.format(original), firstVersion.snapshot());
    }

    @Test
    void newlyCreatedArticleHasAnEmptyVersionHistory() {
        Article saved = wired.service.createArticle(
                developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));

        List<ArticleVersion> history = wired.service.listVersions(developer, saved.id());

        assertTrue(history.isEmpty());
    }

    @Test
    void missingVersionNumberIsRejected() {
        Article saved = wired.service.createArticle(
                developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));

        NotFoundException exception = assertThrows(
                NotFoundException.class, () -> wired.service.getVersion(developer, saved.id(), 7));

        assertEquals("Version 7 was not found.", exception.getMessage());
    }

    @Test
    void listingVersionsForAMissingArticleIsRejected() {
        NotFoundException exception = assertThrows(
                NotFoundException.class, () -> wired.service.listVersions(developer, 999));

        assertEquals("Article 999 was not found.", exception.getMessage());
    }

    @Test
    void readingAVersionForAMissingArticleIsRejected() {
        NotFoundException exception = assertThrows(
                NotFoundException.class, () -> wired.service.getVersion(developer, 999, 1));

        assertEquals("Article 999 was not found.", exception.getMessage());
    }

    @Test
    void adminCannotListVersionsBeforeAnyArticleLookup() {
        AuthorizationException exception = assertThrows(
                AuthorizationException.class, () -> wired.service.listVersions(admin, 999));

        assertEquals(AccessPolicy.AUTHOR_PERMISSION_REQUIRED, exception.getMessage());
    }

    @Test
    void adminCannotReadAVersionBeforeAnyArticleLookup() {
        AuthorizationException exception = assertThrows(
                AuthorizationException.class, () -> wired.service.getVersion(admin, 999, 1));

        assertEquals(AccessPolicy.AUTHOR_PERMISSION_REQUIRED, exception.getMessage());
    }

    @Test
    void nullActorCannotListVersions() {
        ValidationException exception = assertThrows(
                ValidationException.class, () -> wired.service.listVersions(null, 1));

        assertEquals(AccessPolicy.USER_REQUIRED, exception.getMessage());
    }

    @Test
    void nullActorCannotReadAVersion() {
        ValidationException exception = assertThrows(
                ValidationException.class, () -> wired.service.getVersion(null, 1, 1));

        assertEquals(AccessPolicy.USER_REQUIRED, exception.getMessage());
    }

    @Test
    void blankTitleProblemOrStepsInArticleEditAreRejected() {
        ValidationException blankTitle = assertThrows(
                ValidationException.class,
                () -> new ArticleEdit(" ", "Problem", "", "", "Steps"));
        ValidationException blankProblem = assertThrows(
                ValidationException.class,
                () -> new ArticleEdit("Title", " ", "", "", "Steps"));
        ValidationException blankSteps = assertThrows(
                ValidationException.class,
                () -> new ArticleEdit("Title", "Problem", "", "", " "));

        assertEquals("Article title is required.", blankTitle.getMessage());
        assertEquals("Problem description is required.", blankProblem.getMessage());
        assertEquals("Troubleshooting steps are required.", blankSteps.getMessage());
    }

    @Test
    void addSolutionIncrementsVersionResetsStatusPreservesOldSolutionsInSnapshotAndRecordsNonAuthorContributor() {
        User savedDeveloper = wired.users.save(developer);
        User savedReviewer = wired.users.save(reviewer);
        Article saved = wired.service.createArticle(
                savedDeveloper, ArticleCreationFixtures.completeDraft(wired.sql.id()));
        markVerified(saved);

        Article updated = wired.service.addSolution(
                savedReviewer,
                saved.id(),
                new SolutionDraft("Retry with backoff", "Wait and retry the transaction.", List.of()),
                "Added a retry strategy");

        ArticleVersion history = wired.articleVersions.find(saved.id(), 1).orElseThrow();
        assertEquals(2, updated.currentVersion());
        assertEquals(VerificationStatus.UNVERIFIED, updated.status());
        assertEquals(2, updated.solutions().size());
        assertEquals("Lock tables in a fixed order", updated.solutions().getFirst().title());
        assertEquals("Retry with backoff", updated.solutions().get(1).title());
        assertTrue(history.snapshot().contains("Lock tables in a fixed order"));
        assertEquals(List.of(savedReviewer.fullName()),
                wired.service.getArticleDetails(savedDeveloper, saved.id()).contributorNames());
    }

    @Test
    void addSolutionWithBlankExplanationIsRefusedWithoutWrites() {
        Article saved = wired.service.createArticle(
                developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> wired.service.addSolution(
                        developer, saved.id(), new SolutionDraft("Retry", "  ", List.of()), "Note"));

        assertEquals(ArticleValidator.SOLUTION_EXPLANATION_REQUIRED, exception.getMessage());
        assertTrue(wired.articleVersions.findByArticle(saved.id()).isEmpty());
        assertEquals(1, wired.articles.findById(saved.id()).orElseThrow().solutions().size());
        assertEquals(1, wired.articles.findById(saved.id()).orElseThrow().currentVersion());
    }

    @Test
    void addSolutionWithNullSnippetIsRefusedWithoutWrites() {
        Article saved = wired.service.createArticle(
                developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));
        List<SnippetDraft> snippets = new ArrayList<>();
        snippets.add(null);

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> wired.service.addSolution(
                        developer,
                        saved.id(),
                        new SolutionDraft("Retry", "Wait and retry.", snippets),
                        "Note"));

        assertEquals(ArticleValidator.SNIPPET_MISSING, exception.getMessage());
        assertTrue(wired.articleVersions.findByArticle(saved.id()).isEmpty());
        assertEquals(1, wired.articles.findById(saved.id()).orElseThrow().currentVersion());
    }

    @Test
    void addSnippetIncrementsVersionResetsStatusSavesSnapshotAndRecordsContributor() {
        User savedDeveloper = wired.users.save(developer);
        User savedReviewer = wired.users.save(reviewer);
        Article saved = wired.service.createArticle(
                savedDeveloper, ArticleCreationFixtures.completeDraft(wired.sql.id()));
        markVerified(saved);
        int solutionId = saved.solutions().getFirst().id();

        Article updated = wired.service.addSnippet(
                savedReviewer,
                saved.id(),
                solutionId,
                new SnippetDraft("SQL", "SET lock_timeout = '5s';", "Fail faster."),
                "Added a timeout snippet");

        ArticleVersion history = wired.articleVersions.find(saved.id(), 1).orElseThrow();
        assertEquals(2, updated.currentVersion());
        assertEquals(VerificationStatus.UNVERIFIED, updated.status());
        assertEquals(1, updated.solutions().getFirst().snippets().size());
        assertEquals("SET lock_timeout = '5s';", updated.solutions().getFirst().snippets().getFirst().codeText());
        assertTrue(history.snapshot().contains("Lock tables in a fixed order"));
        assertEquals(List.of(savedReviewer.fullName()),
                wired.service.getArticleDetails(savedDeveloper, saved.id()).contributorNames());
    }

    @Test
    void addSnippetRejectsSolutionBelongingToAnotherArticle() {
        Article first = wired.service.createArticle(
                developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));
        Article second = wired.service.createArticle(
                developer, namedDraft("Second article"));
        int foreignSolutionId = second.solutions().getFirst().id();

        NotFoundException exception = assertThrows(
                NotFoundException.class,
                () -> wired.service.addSnippet(
                        developer,
                        first.id(),
                        foreignSolutionId,
                        new SnippetDraft("SQL", "SELECT 1;", ""),
                        "Note"));

        assertEquals("Solution " + foreignSolutionId + " was not found.", exception.getMessage());
        assertTrue(wired.articleVersions.findByArticle(first.id()).isEmpty());
        assertEquals(1, wired.articles.findById(first.id()).orElseThrow().currentVersion());
    }

    @Test
    void editSolutionUpdatesTitleAndExplanationIncrementsVersionResetsStatusAndKeepsSnippets() {
        Article saved = wired.service.createArticle(
                developer,
                ArticleCreationFixtures.completeDraft(
                        wired.sql.id(),
                        List.of("deadlock"),
                        List.of(ArticleCreationFixtures.solutionWithSnippets(
                                ArticleCreationFixtures.snippet("SQL", "LOCK TABLE parent;")))));
        markVerified(saved);
        Solution original = saved.solutions().getFirst();

        Article updated = wired.service.editSolution(
                developer,
                saved.id(),
                original.id(),
                "Use a single lock order",
                "Always lock parent, then child.",
                "Clarified the lock order");

        Solution edited = updated.solutions().getFirst();
        assertEquals(2, updated.currentVersion());
        assertEquals(VerificationStatus.UNVERIFIED, updated.status());
        assertEquals("Use a single lock order", edited.title());
        assertEquals("Always lock parent, then child.", edited.explanation());
        assertEquals(original.createdBy(), edited.createdBy());
        assertEquals(original.createdAt(), edited.createdAt());
        assertEquals(1, edited.snippets().size());
        assertEquals("LOCK TABLE parent;", edited.snippets().getFirst().codeText());
    }

    @Test
    void editSolutionWithNoChangesIsRefusedWithoutVersionBump() {
        Article saved = wired.service.createArticle(
                developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));
        Solution original = saved.solutions().getFirst();

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> wired.service.editSolution(
                        developer,
                        saved.id(),
                        original.id(),
                        "  " + original.title() + "  ",
                        "  " + original.explanation() + "  ",
                        "Note"));

        assertEquals(ArticleService.NO_CHANGES_MESSAGE, exception.getMessage());
        assertTrue(wired.articleVersions.findByArticle(saved.id()).isEmpty());
        assertEquals(1, wired.articles.findById(saved.id()).orElseThrow().currentVersion());
    }

    @Test
    void editSolutionWithBlankExplanationIsRefusedWithoutWrites() {
        Article saved = wired.service.createArticle(
                developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));
        Solution original = saved.solutions().getFirst();

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> wired.service.editSolution(
                        developer, saved.id(), original.id(), original.title(), "  ", "Note"));

        assertEquals("Solution explanation is required.", exception.getMessage());
        assertTrue(wired.articleVersions.findByArticle(saved.id()).isEmpty());
        assertEquals(original.explanation(),
                wired.articles.findById(saved.id()).orElseThrow().solutions().getFirst().explanation());
    }

    @Test
    void editSolutionRejectsSolutionBelongingToAnotherArticle() {
        Article first = wired.service.createArticle(
                developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));
        Article second = wired.service.createArticle(developer, namedDraft("Second article"));
        int foreignSolutionId = second.solutions().getFirst().id();

        NotFoundException exception = assertThrows(
                NotFoundException.class,
                () -> wired.service.editSolution(
                        developer, first.id(), foreignSolutionId, "New title", "New explanation", "Note"));

        assertEquals("Solution " + foreignSolutionId + " was not found.", exception.getMessage());
        assertEquals(1, wired.articles.findById(first.id()).orElseThrow().currentVersion());
    }

    @Test
    void addTagsAddsOnlyNewNormalizedTagsIncrementsVersionResetsStatusAndRecordsContributor() {
        User savedDeveloper = wired.users.save(developer);
        User savedReviewer = wired.users.save(reviewer);
        Article saved = wired.service.createArticle(
                savedDeveloper, ArticleCreationFixtures.completeDraft(wired.sql.id()));
        markVerified(saved);

        Article updated = wired.service.addTags(
                savedReviewer, saved.id(), List.of(" Deadlock ", "locking", "LOCKING"), "Added locking tag");

        assertEquals(2, updated.currentVersion());
        assertEquals(VerificationStatus.UNVERIFIED, updated.status());
        assertEquals(List.of("deadlock", "locking"), updated.tags().stream().map(Tag::name).toList());
        assertEquals(List.of(savedReviewer.fullName()),
                wired.service.getArticleDetails(savedDeveloper, saved.id()).contributorNames());
        String previousSnapshot = ArticleSnapshotFormatter.format(saved);
        String updatedSnapshot = ArticleSnapshotFormatter.format(updated);
        assertNotEquals(previousSnapshot, updatedSnapshot);
        assertTrue(updatedSnapshot.contains("Tags: deadlock, locking"));
        assertFalse(updatedSnapshot.contains("stored-hash-"));
    }

    @Test
    void addTagsWhenAllTagsAlreadyExistIsRefusedWithoutVersionBump() {
        Article saved = wired.service.createArticle(
                developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> wired.service.addTags(developer, saved.id(), List.of("DEADLOCK"), "Note"));

        assertEquals(ArticleService.NO_NEW_TAGS_MESSAGE, exception.getMessage());
        assertTrue(wired.articleVersions.findByArticle(saved.id()).isEmpty());
        assertEquals(1, wired.articles.findById(saved.id()).orElseThrow().currentVersion());
    }

    @Test
    void addTagsWithBlankOnlyInputIsRefusedWithoutWrites() {
        Article saved = wired.service.createArticle(
                developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> wired.service.addTags(developer, saved.id(), List.of("  ", ""), "Note"));

        assertEquals(ArticleService.TAGS_REQUIRED, exception.getMessage());
        assertTrue(wired.articleVersions.findByArticle(saved.id()).isEmpty());
        assertEquals(1, wired.articles.findById(saved.id()).orElseThrow().tags().size());
    }

    @Test
    void adminCannotAddSolution() {
        AuthorizationException exception = assertThrows(
                AuthorizationException.class,
                () -> wired.service.addSolution(
                        admin, 999, ArticleCreationFixtures.solutionWithoutSnippets(), "Note"));

        assertEquals(AccessPolicy.AUTHOR_PERMISSION_REQUIRED, exception.getMessage());
    }

    @Test
    void adminCannotAddSnippet() {
        AuthorizationException exception = assertThrows(
                AuthorizationException.class,
                () -> wired.service.addSnippet(
                        admin, 999, 1, new SnippetDraft("SQL", "SELECT 1;", ""), "Note"));

        assertEquals(AccessPolicy.AUTHOR_PERMISSION_REQUIRED, exception.getMessage());
    }

    @Test
    void adminCannotEditSolution() {
        AuthorizationException exception = assertThrows(
                AuthorizationException.class,
                () -> wired.service.editSolution(admin, 999, 1, "Title", "Explanation", "Note"));

        assertEquals(AccessPolicy.AUTHOR_PERMISSION_REQUIRED, exception.getMessage());
    }

    @Test
    void adminCannotAddTags() {
        AuthorizationException exception = assertThrows(
                AuthorizationException.class,
                () -> wired.service.addTags(admin, 999, List.of("locking"), "Note"));

        assertEquals(AccessPolicy.AUTHOR_PERMISSION_REQUIRED, exception.getMessage());
    }

    @Test
    void missingTitleDoesNotWriteAnyArticle() {
        ArticleDraft draft = new ArticleDraft(
                "",
                wired.sql.id(),
                "Two updates wait on each other.",
                "",
                "",
                "Lock the parent row first.",
                List.of("deadlock"),
                List.of(ArticleCreationFixtures.solutionWithoutSnippets()));

        ValidationException exception =
                assertThrows(ValidationException.class, () -> wired.service.createArticle(developer, draft));

        assertEquals(ArticleValidator.TITLE_REQUIRED, exception.getMessage());
        assertTrue(wired.articles.findAll().isEmpty());
    }

    @Test
    void adminListsAllArticlesInMixedStatusOrderedById() {
        User bob = ArticleCreationFixtures.user(4, "bob", Role.DEVELOPER);
        Article first = wired.service.createArticle(developer, namedDraft("Alice unverified"));
        Article second = wired.service.createArticle(bob, namedDraft("Bob unverified"));
        Article third = wired.service.createArticle(developer, namedDraft("Alice verified"));
        Article fourth = wired.service.createArticle(bob, namedDraft("Bob verified"));
        Article fifth = wired.service.createArticle(developer, namedDraft("Alice edited"));
        wired.articles.updateVerificationStatus(third.id(), VerificationStatus.VERIFIED);
        wired.articles.updateVerificationStatus(fourth.id(), VerificationStatus.VERIFIED);
        wired.service.editArticle(reviewer, fifth.id(), editedTitle("Alice edited v2"), "Clarified the lock order");

        List<AdminArticleItem> listed = wired.service.listAll(admin);

        assertEquals(5, listed.size());
        assertEquals(
                new AdminArticleItem(
                        first.id(),
                        "Alice unverified",
                        "SQL",
                        VerificationStatus.UNVERIFIED,
                        developer.fullName(),
                        1),
                listed.get(0));
        assertEquals(
                new AdminArticleItem(
                        second.id(), "Bob unverified", "SQL", VerificationStatus.UNVERIFIED, bob.fullName(), 1),
                listed.get(1));
        assertEquals(
                new AdminArticleItem(
                        third.id(), "Alice verified", "SQL", VerificationStatus.VERIFIED, developer.fullName(), 1),
                listed.get(2));
        assertEquals(
                new AdminArticleItem(
                        fourth.id(), "Bob verified", "SQL", VerificationStatus.VERIFIED, bob.fullName(), 1),
                listed.get(3));
        assertEquals(
                new AdminArticleItem(
                        fifth.id(),
                        "Alice edited v2",
                        "SQL",
                        VerificationStatus.UNVERIFIED,
                        developer.fullName(),
                        2),
                listed.get(4));
    }

    @Test
    void listAllReturnsEmptyListWhenNoArticlesExist() {
        List<AdminArticleItem> listed = wired.service.listAll(admin);

        assertTrue(listed.isEmpty());
    }

    @Test
    void developerCannotListAllArticlesBeforeAnyRepositoryCall() {
        RejectingFindAllArticleRepository articles = new RejectingFindAllArticleRepository(wired.articles);
        ArticleService service = articleService(articles);

        AuthorizationException exception =
                assertThrows(AuthorizationException.class, () -> service.listAll(developer));

        assertEquals("Admin permission is required.", exception.getMessage());
        assertEquals(0, articles.findAllCalls());
    }

    @Test
    void reviewerCannotListAllArticlesBeforeAnyRepositoryCall() {
        RejectingFindAllArticleRepository articles = new RejectingFindAllArticleRepository(wired.articles);
        ArticleService service = articleService(articles);

        AuthorizationException exception =
                assertThrows(AuthorizationException.class, () -> service.listAll(reviewer));

        assertEquals("Admin permission is required.", exception.getMessage());
        assertEquals(0, articles.findAllCalls());
    }

    @Test
    void nullActorCannotListAllArticlesBeforeAnyRepositoryCall() {
        RejectingFindAllArticleRepository articles = new RejectingFindAllArticleRepository(wired.articles);
        ArticleService service = articleService(articles);

        ValidationException exception = assertThrows(ValidationException.class, () -> service.listAll(null));

        assertEquals("User is required.", exception.getMessage());
        assertEquals(0, articles.findAllCalls());
    }

    @Test
    void listByAuthorReturnsOnlyAuthoredArticlesOrderedByIdWithVersion() {
        User bob = ArticleCreationFixtures.user(4, "bob", Role.DEVELOPER);
        Article first = wired.service.createArticle(developer, namedDraft("Alice first"));
        wired.service.createArticle(bob, namedDraft("Bob article"));
        Article second = wired.service.createArticle(developer, namedDraft("Alice second"));
        wired.service.editArticle(developer, first.id(), editedTitle("Alice first v2"), "Clarified the lock order");

        List<AuthoredArticleItem> listed = wired.service.listByAuthor(developer);

        assertEquals(2, listed.size());
        assertEquals(
                new AuthoredArticleItem(first.id(), "Alice first v2", "SQL", VerificationStatus.UNVERIFIED, 2),
                listed.get(0));
        assertEquals(
                new AuthoredArticleItem(second.id(), "Alice second", "SQL", VerificationStatus.UNVERIFIED, 1),
                listed.get(1));
    }

    @Test
    void listByAuthorExcludesContributorOnlyArticles() {
        User bob = ArticleCreationFixtures.user(4, "bob", Role.DEVELOPER);
        Article bobArticle = wired.service.createArticle(bob, namedDraft("Bob article"));
        wired.service.editArticle(developer, bobArticle.id(), editedTitle("Bob article v2"), "Clarified the lock order");

        List<AuthoredArticleItem> listed = wired.service.listByAuthor(developer);

        assertTrue(listed.isEmpty());
    }

    @Test
    void listByAuthorReturnsEmptyListWhenUserHasNotAuthoredAny() {
        List<AuthoredArticleItem> listed = wired.service.listByAuthor(developer);

        assertTrue(listed.isEmpty());
    }

    @Test
    void adminCannotListByAuthorBeforeAnyRepositoryCall() {
        RejectingFindByAuthorArticleRepository articles = new RejectingFindByAuthorArticleRepository(wired.articles);
        ArticleService service = articleService(articles);

        AuthorizationException exception =
                assertThrows(AuthorizationException.class, () -> service.listByAuthor(admin));

        assertEquals("Developer or reviewer permission is required.", exception.getMessage());
        assertEquals(0, articles.findByAuthorCalls());
    }

    @Test
    void nullActorCannotListByAuthorBeforeAnyRepositoryCall() {
        RejectingFindByAuthorArticleRepository articles = new RejectingFindByAuthorArticleRepository(wired.articles);
        ArticleService service = articleService(articles);

        ValidationException exception = assertThrows(ValidationException.class, () -> service.listByAuthor(null));

        assertEquals("User is required.", exception.getMessage());
        assertEquals(0, articles.findByAuthorCalls());
    }

    private Article createThreeVersionArticle() {
        Article created = wired.service.createArticle(
                developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));
        wired.service.editArticle(developer, created.id(), editedTitle("First revision"), "Initial clarification");
        wired.service.editArticle(reviewer, created.id(), editedTitle("Second revision"), "Second clarification");
        return created;
    }

    private ArticleDraft namedDraft(String title) {
        ArticleDraft draft = ArticleCreationFixtures.completeDraft(wired.sql.id());
        return new ArticleDraft(
                title,
                draft.categoryId(),
                draft.problemDescription(),
                draft.environment(),
                draft.rootCause(),
                draft.troubleshootingSteps(),
                draft.tags(),
                draft.solutions());
    }

    private ArticleService articleService(ArticleRepository articles) {
        return new ArticleService(
                new AccessPolicy(),
                wired.validator,
                articles,
                wired.tags,
                wired.categories,
                wired.articleVersions,
                wired.verifications,
                wired.ratings,
                wired.encounters,
                new ImmediateTransactionManager(),
                new ArticleRevisionWriter(
                        articles,
                        wired.articleVersions,
                        wired.contributors,
                        new ImmediateTransactionManager(), Clock.systemUTC()), Clock.systemUTC());
    }

    private static ArticleEdit editedTitle(String title) {
        return new ArticleEdit(
                title,
                "Two updates wait on each other.",
                "PostgreSQL 16",
                "Lock order differs between jobs.",
                "Lock the parent row first.");
    }

    private void markVerified(Article saved) {
        Article verified = new Article(
                saved.id(),
                saved.title(),
                saved.category(),
                saved.problemDescription(),
                saved.environment(),
                saved.rootCause(),
                saved.troubleshootingSteps(),
                VerificationStatus.VERIFIED,
                saved.author(),
                saved.currentVersion(),
                saved.createdAt(),
                saved.updatedAt(),
                saved.solutions(),
                saved.tags(),
                saved.contributors());
        wired.articles.updateContent(verified);
    }

    private ArticleService serviceThatFailsIfInsertRuns() {
        return new ArticleService(
                new AccessPolicy(),
                wired.validator,
                new FailOnInsertArticleRepository(wired.articles),
                new FailOnWriteTagRepository(),
                wired.categories,
                wired.articleVersions,
                wired.verifications,
                wired.ratings,
                wired.encounters,
                new ImmediateTransactionManager(),
                new ArticleRevisionWriter(
                        wired.articles,
                        wired.articleVersions,
                        wired.contributors,
                        new ImmediateTransactionManager(), Clock.systemUTC()), Clock.systemUTC());
    }

    private static ArticleVersion historyRow(int articleId, User editor) {
        return new ArticleVersion(
                0,
                articleId,
                1,
                "Initial snapshot",
                "Initial draft",
                editor,
                LocalDateTime.of(2026, 12, 22, 9, 15));
    }

    private static Verification verificationRecord(int articleId, User reviewer) {
        return new Verification(
                0,
                articleId,
                VerificationStatus.VERIFIED,
                reviewer,
                "Reproduced the fix.",
                LocalDateTime.of(2026, 12, 22, 14, 0));
    }

    private static final class FailOnInsertArticleRepository implements ArticleRepository {

        private final ArticleRepository delegate;

        private FailOnInsertArticleRepository(ArticleRepository delegate) {
            this.delegate = delegate;
        }

        @Override
        public int insert(Article article) {
            throw new AssertionError("The article repository must not be called after failed validation.");
        }

        @Override
        public Optional<Article> findById(int articleId) {
            return delegate.findById(articleId);
        }

        @Override
        public void updateContent(Article article) {
            delegate.updateContent(article);
        }

        @Override
        public Solution addSolution(int articleId, Solution solution) {
            return delegate.addSolution(articleId, solution);
        }

        @Override
        public CodeSnippet addSnippet(int solutionId, CodeSnippet snippet) {
            return delegate.addSnippet(solutionId, snippet);
        }

        @Override
        public void updateSolution(Solution solution) {
            delegate.updateSolution(solution);
        }

        @Override
        public void addTag(int articleId, Tag tag) {
            delegate.addTag(articleId, tag);
        }

        @Override
        public List<AuthoredArticleItem> findByAuthor(int authorId) {
            return delegate.findByAuthor(authorId);
        }

        @Override
        public List<AdminArticleItem> findAll() {
            return delegate.findAll();
        }

        @Override
        public List<ReviewQueueItem> findUnverified(int reviewerId) {
            return delegate.findUnverified(reviewerId);
        }

        @Override
        public void updateVerificationStatus(int articleId, VerificationStatus status) {
            delegate.updateVerificationStatus(articleId, status);
        }
    }

    private static final class RejectingFindAllArticleRepository implements ArticleRepository {

        private final ArticleRepository delegate;
        private int findAllCalls;

        private RejectingFindAllArticleRepository(ArticleRepository delegate) {
            this.delegate = delegate;
        }

        int findAllCalls() {
            return findAllCalls;
        }

        @Override
        public int insert(Article article) {
            return delegate.insert(article);
        }

        @Override
        public Optional<Article> findById(int articleId) {
            return delegate.findById(articleId);
        }

        @Override
        public void updateContent(Article article) {
            delegate.updateContent(article);
        }

        @Override
        public Solution addSolution(int articleId, Solution solution) {
            return delegate.addSolution(articleId, solution);
        }

        @Override
        public CodeSnippet addSnippet(int solutionId, CodeSnippet snippet) {
            return delegate.addSnippet(solutionId, snippet);
        }

        @Override
        public void updateSolution(Solution solution) {
            delegate.updateSolution(solution);
        }

        @Override
        public void addTag(int articleId, Tag tag) {
            delegate.addTag(articleId, tag);
        }

        @Override
        public List<AuthoredArticleItem> findByAuthor(int authorId) {
            return delegate.findByAuthor(authorId);
        }

        @Override
        public List<AdminArticleItem> findAll() {
            findAllCalls++;
            throw new AssertionError("findAll must not be called before authorization.");
        }

        @Override
        public List<ReviewQueueItem> findUnverified(int reviewerId) {
            return delegate.findUnverified(reviewerId);
        }

        @Override
        public void updateVerificationStatus(int articleId, VerificationStatus status) {
            delegate.updateVerificationStatus(articleId, status);
        }
    }

    private static final class RejectingFindByAuthorArticleRepository implements ArticleRepository {

        private final ArticleRepository delegate;
        private int findByAuthorCalls;

        private RejectingFindByAuthorArticleRepository(ArticleRepository delegate) {
            this.delegate = delegate;
        }

        int findByAuthorCalls() {
            return findByAuthorCalls;
        }

        @Override
        public int insert(Article article) {
            return delegate.insert(article);
        }

        @Override
        public Optional<Article> findById(int articleId) {
            return delegate.findById(articleId);
        }

        @Override
        public void updateContent(Article article) {
            delegate.updateContent(article);
        }

        @Override
        public Solution addSolution(int articleId, Solution solution) {
            return delegate.addSolution(articleId, solution);
        }

        @Override
        public CodeSnippet addSnippet(int solutionId, CodeSnippet snippet) {
            return delegate.addSnippet(solutionId, snippet);
        }

        @Override
        public void updateSolution(Solution solution) {
            delegate.updateSolution(solution);
        }

        @Override
        public void addTag(int articleId, Tag tag) {
            delegate.addTag(articleId, tag);
        }

        @Override
        public List<AuthoredArticleItem> findByAuthor(int authorId) {
            findByAuthorCalls++;
            throw new AssertionError("findByAuthor must not be called before authorization.");
        }

        @Override
        public List<AdminArticleItem> findAll() {
            return delegate.findAll();
        }

        @Override
        public List<ReviewQueueItem> findUnverified(int reviewerId) {
            return delegate.findUnverified(reviewerId);
        }

        @Override
        public void updateVerificationStatus(int articleId, VerificationStatus status) {
            delegate.updateVerificationStatus(articleId, status);
        }
    }

    private static final class FailOnWriteTagRepository implements TagRepository {

        @Override
        public Tag findOrCreate(String tagName) {
            throw new AssertionError("Tags must not be resolved after failed validation.");
        }
    }
}
