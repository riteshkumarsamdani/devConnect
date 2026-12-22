package com.devconnect.repository.memory;

import com.devconnect.domain.ArticleVersion;
import com.devconnect.exception.DuplicateException;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.ArticleVersionRepository;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class InMemoryArticleVersionRepository implements ArticleVersionRepository {

    private final InMemoryStore store;

    public InMemoryArticleVersionRepository() {
        this(new InMemoryStore());
    }

    public InMemoryArticleVersionRepository(InMemoryStore store) {
        this.store = Objects.requireNonNull(store, "store");
    }

    @Override
    public ArticleVersion insert(ArticleVersion version) {
        ArticleVersion incoming = requireVersion(version);
        find(incoming.articleId(), incoming.versionNumber()).ifPresent(existing -> {
            throw new DuplicateException(
                    "Version " + incoming.versionNumber() + " already exists for article " + incoming.articleId() + ".");
        });
        if (incoming.id() > 0 && store.versions.containsKey(incoming.id())) {
            throw new DuplicateException("Article version id " + incoming.id() + " is already in use.");
        }
        int versionId = store.versionIds.assign(incoming.id());
        ArticleVersion saved = new ArticleVersion(
                versionId,
                incoming.articleId(),
                incoming.versionNumber(),
                incoming.snapshot(),
                incoming.changeNote(),
                incoming.editor(),
                incoming.savedAt());
        store.versions.put(versionId, saved);
        return saved;
    }

    @Override
    public List<ArticleVersion> findByArticle(int articleId) {
        return store.versions.values().stream()
                .filter(version -> version.articleId() == articleId)
                .sorted(Comparator.comparingInt(ArticleVersion::versionNumber))
                .toList();
    }

    @Override
    public Optional<ArticleVersion> find(int articleId, int versionNumber) {
        return store.versions.values().stream()
                .filter(version -> version.articleId() == articleId && version.versionNumber() == versionNumber)
                .findFirst();
    }

    private static ArticleVersion requireVersion(ArticleVersion version) {
        if (version == null) {
            throw new ValidationException("Article version is required.");
        }
        return version;
    }
}
