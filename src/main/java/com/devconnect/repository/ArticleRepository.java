package com.devconnect.repository;

import com.devconnect.domain.Article;
import com.devconnect.domain.CodeSnippet;
import com.devconnect.domain.Solution;
import com.devconnect.domain.Tag;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.AdminArticleItem;
import com.devconnect.dto.AuthoredArticleItem;
import com.devconnect.dto.ReviewQueueItem;
import java.util.List;
import java.util.Optional;

public interface ArticleRepository {

    int insert(Article article);

    Optional<Article> findById(int articleId);

    void updateContent(Article article);

    Solution addSolution(int articleId, Solution solution);

    CodeSnippet addSnippet(int solutionId, CodeSnippet snippet);

    void updateSolution(Solution solution);

    void addTag(int articleId, Tag tag);

    List<AuthoredArticleItem> findByAuthor(int authorId);

    List<AdminArticleItem> findAll();

    List<ReviewQueueItem> findUnverified(int reviewerId);

    void updateVerificationStatus(int articleId, VerificationStatus status);
}
