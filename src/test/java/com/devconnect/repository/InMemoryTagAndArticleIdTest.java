package com.devconnect.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.devconnect.domain.Article;
import com.devconnect.domain.Category;
import com.devconnect.domain.Tag;
import com.devconnect.domain.User;
import com.devconnect.repository.memory.InMemoryArticleRepository;
import com.devconnect.repository.memory.InMemoryCategoryRepository;
import com.devconnect.repository.memory.InMemoryStore;
import com.devconnect.repository.memory.InMemoryTagRepository;
import com.devconnect.repository.memory.InMemoryUserRepository;

import org.junit.jupiter.api.Test;

class InMemoryTagAndArticleIdTest {

    @Test
    void findOrCreateReusesATagThatDiffersOnlyByCase() {
        InMemoryTagRepository tags = new InMemoryTagRepository();

        Tag first = tags.findOrCreate("Deadlock");
        Tag reused = tags.findOrCreate(" deadlock ");

        assertEquals(1, first.id());
        assertEquals(first.id(), reused.id());
        assertEquals("Deadlock", reused.name());
    }

    @Test
    void articleInsertAssignsIdsToTheArticleSolutionsAndSnippets() {
        InMemoryStore store = new InMemoryStore();
        User author = new InMemoryUserRepository(store).save(RepositoryFixtures.unsavedAlice());
        Category category = new InMemoryCategoryRepository(store).save(RepositoryFixtures.unsavedCategory("SQL"));
        InMemoryArticleRepository articles = new InMemoryArticleRepository(store);

        int articleId = articles.insert(RepositoryFixtures.unsavedArticle(author, category));
        Article loaded = articles.findById(articleId).orElseThrow();

        assertEquals(1, articleId);
        assertEquals(1, loaded.id());
        assertEquals(1, loaded.solutions().getFirst().id());
    }
}
