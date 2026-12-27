package com.devconnect.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.Category;
import com.devconnect.domain.Encounter;
import com.devconnect.domain.User;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.ArticleSummary;
import com.devconnect.dto.AuthoredArticleItem;
import com.devconnect.repository.memory.InMemoryArticleRepository;
import com.devconnect.repository.memory.InMemoryCategoryRepository;
import com.devconnect.repository.memory.InMemoryContributorRepository;
import com.devconnect.repository.memory.InMemoryEncounterRepository;
import com.devconnect.repository.memory.InMemoryStore;
import com.devconnect.repository.memory.InMemoryUserRepository;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class InMemoryArticleAndEncounterRepositoryTest {

    private static final LocalDate ENCOUNTERED_ON = LocalDate.of(2026, 12, 21);

    private InMemoryStore store;
    private InMemoryArticleRepository articles;
    private InMemoryEncounterRepository encounters;
    private InMemoryContributorRepository contributors;
    private User alice;
    private User bob;
    private Category sql;
    private Category java;

    @BeforeEach
    void setUp() {
        store = new InMemoryStore();
        InMemoryUserRepository users = new InMemoryUserRepository(store);
        InMemoryCategoryRepository categories = new InMemoryCategoryRepository(store);
        articles = new InMemoryArticleRepository(store);
        encounters = new InMemoryEncounterRepository(store);
        contributors = new InMemoryContributorRepository(store);
        alice = users.save(RepositoryFixtures.unsavedAlice());
        bob = users.save(RepositoryFixtures.unsavedUser("bob", "bob@devconnect.local"));
        sql = categories.save(RepositoryFixtures.unsavedCategory("SQL"));
        java = categories.save(RepositoryFixtures.unsavedCategory("Java"));
    }

    @Test
    void articleInsertAssignsIdsToSolutionsAndSnippets() {
        int articleId = articles.insert(RepositoryFixtures.unsavedArticleWithSnippet(alice, sql));

        Article loaded = articles.findById(articleId).orElseThrow();

        assertEquals(1, loaded.id());
        assertEquals(1, loaded.solutions().getFirst().id());
        assertEquals(1, loaded.solutions().getFirst().snippets().getFirst().id());
    }

    @Test
    void findByAuthorReturnsOnlyThatAuthorsArticles() {
        int aliceArticleId = articles.insert(RepositoryFixtures.unsavedArticle("Alice article", alice, sql));
        articles.insert(RepositoryFixtures.unsavedArticle("Bob article", bob, sql));

        List<AuthoredArticleItem> aliceArticles = articles.findByAuthor(alice.id());

        assertEquals(1, aliceArticles.size());
        assertEquals(
                new AuthoredArticleItem(
                        aliceArticleId, "Alice article", "SQL", VerificationStatus.UNVERIFIED, 1),
                aliceArticles.getFirst());
    }

    @Test
    void findByIdIncludesContributorsAddedAfterInsert() {
        int articleId = articles.insert(RepositoryFixtures.unsavedArticle(alice, sql));

        contributors.addIfAbsent(articleId, bob.id());
        Article loaded = articles.findById(articleId).orElseThrow();

        assertEquals(1, loaded.contributors().size());
        assertTrue(loaded.contributors().contains(bob));
    }

    @Test
    void frequentProblemsListsEncounteredArticlesAcrossCategories() {
        int sqlArticleId = articles.insert(RepositoryFixtures.unsavedArticle("SQL deadlock", alice, sql));
        int javaArticleId = articles.insert(RepositoryFixtures.unsavedArticle("Java leak", alice, java));
        articles.insert(RepositoryFixtures.unsavedArticle("Unused article", alice, sql));
        encounters.addIfAbsent(new Encounter(0, sqlArticleId, bob, ENCOUNTERED_ON));
        encounters.addIfAbsent(new Encounter(0, javaArticleId, bob, ENCOUNTERED_ON));
        encounters.addIfAbsent(new Encounter(0, javaArticleId, alice, ENCOUNTERED_ON));

        List<ArticleSummary> frequent = encounters.frequentProblems();

        assertEquals(List.of("Java leak", "SQL deadlock"), frequent.stream().map(ArticleSummary::title).toList());
        assertEquals(2, frequent.getFirst().encounterCount());
    }

    @Test
    void frequentProblemsInCategoryReturnsOnlyTheRequestedCategory() {
        int sqlArticleId = articles.insert(RepositoryFixtures.unsavedArticle("SQL deadlock", alice, sql));
        int javaArticleId = articles.insert(RepositoryFixtures.unsavedArticle("Java leak", alice, java));
        encounters.addIfAbsent(new Encounter(0, sqlArticleId, bob, ENCOUNTERED_ON));
        encounters.addIfAbsent(new Encounter(0, javaArticleId, bob, ENCOUNTERED_ON));

        List<ArticleSummary> frequent = encounters.frequentProblemsInCategory(sql.id());

        assertEquals(1, frequent.size());
        assertEquals("SQL deadlock", frequent.getFirst().title());
    }
}
