package com.devconnect.repository;

import com.devconnect.domain.ArticleVersion;
import java.util.List;
import java.util.Optional;

/**
 * History rows are immutable: insert and read only.
 */
public interface ArticleVersionRepository {

    ArticleVersion insert(ArticleVersion version);

    List<ArticleVersion> findByArticle(int articleId);

    Optional<ArticleVersion> find(int articleId, int versionNumber);
}
