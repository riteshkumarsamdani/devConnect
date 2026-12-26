package com.devconnect.service;

import com.devconnect.domain.Article;
import com.devconnect.domain.ArticleVersion;
import com.devconnect.domain.User;
import com.devconnect.dto.ArticleEdit;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.ArticleRepository;
import com.devconnect.repository.ArticleVersionRepository;
import com.devconnect.repository.ContributorRepository;
import com.devconnect.repository.TransactionManager;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Persists one article revision: history snapshot first, then the updated article row,
 * then records a non-author editor as a contributor. History, content, and contributor writes
 * share a single {@link TransactionManager} boundary so a failure rolls them back together.
 */
public final class ArticleRevisionWriter {

    private static final String ARTICLE_NOT_LOADED = "The article could not be loaded.";
    private static final String CHANGE_NOTE_REQUIRED = "Change note is required.";

    private final ArticleRepository articles;
    private final ArticleVersionRepository articleVersions;
    private final ContributorRepository contributors;
    private final TransactionManager transactionManager;

    public ArticleRevisionWriter(
            ArticleRepository articles,
            ArticleVersionRepository articleVersions,
            ContributorRepository contributors,
            TransactionManager transactionManager) {
        this.articles = Objects.requireNonNull(articles, "articles");
        this.articleVersions = Objects.requireNonNull(articleVersions, "articleVersions");
        this.contributors = Objects.requireNonNull(contributors, "contributors");
        this.transactionManager = Objects.requireNonNull(transactionManager, "transactionManager");
    }

    public Article saveRevision(Article current, User editor, String changeNote, ArticleEdit edit) {
        Article requiredCurrent = Objects.requireNonNull(current, "current");
        User requiredEditor = Objects.requireNonNull(editor, "editor");
        ArticleEdit requiredEdit = Objects.requireNonNull(edit, "edit");
        String note = requireChangeNote(changeNote);
        return transactionManager.inTransaction(
                () -> persistRevision(requiredCurrent, requiredEditor, note, requiredEdit, null));
    }

    Article saveRevision(
            Article current, User editor, String changeNote, Consumer<LocalDateTime> childChange) {
        Article requiredCurrent = Objects.requireNonNull(current, "current");
        User requiredEditor = Objects.requireNonNull(editor, "editor");
        Consumer<LocalDateTime> requiredChildChange = Objects.requireNonNull(childChange, "childChange");
        String note = requireChangeNote(changeNote);
        return transactionManager.inTransaction(
                () -> persistRevision(requiredCurrent, requiredEditor, note, null, requiredChildChange));
    }

    private Article persistRevision(
            Article current,
            User editor,
            String changeNote,
            ArticleEdit edit,
            Consumer<LocalDateTime> childChange) {
        LocalDateTime savedAt = LocalDateTime.now();
        String snapshot = ArticleSnapshotFormatter.format(current);
        ArticleVersion history = new ArticleVersion(
                0, current.id(), current.currentVersion(), snapshot, changeNote, editor, savedAt);
        articleVersions.insert(history);
        Article updated = revisedArticle(current, edit, savedAt);
        articles.updateContent(updated);
        if (childChange != null) {
            childChange.accept(savedAt);
        }
        if (!current.isAuthoredBy(editor)) {
            contributors.addIfAbsent(current.id(), editor.id());
        }
        return articles.findById(current.id())
                .orElseThrow(() -> new DataAccessException(ARTICLE_NOT_LOADED));
    }

    private static Article revisedArticle(Article current, ArticleEdit edit, LocalDateTime savedAt) {
        if (edit != null) {
            return current.withRevisedContent(
                    edit.title(),
                    edit.problemDescription(),
                    edit.environment(),
                    edit.rootCause(),
                    edit.troubleshootingSteps(),
                    savedAt);
        }
        return current.withRevisedContent(
                current.title(),
                current.problemDescription(),
                current.environment(),
                current.rootCause(),
                current.troubleshootingSteps(),
                savedAt);
    }

    private static String requireChangeNote(String changeNote) {
        if (changeNote == null || changeNote.isBlank()) {
            throw new ValidationException(CHANGE_NOTE_REQUIRED);
        }
        return changeNote.trim();
    }
}
