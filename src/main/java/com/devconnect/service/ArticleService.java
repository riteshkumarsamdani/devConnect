package com.devconnect.service;

import com.devconnect.domain.Article;
import com.devconnect.domain.ArticleVersion;
import com.devconnect.domain.Category;
import com.devconnect.domain.CodeSnippet;
import com.devconnect.domain.Solution;
import com.devconnect.domain.Tag;
import com.devconnect.domain.User;
import com.devconnect.domain.Verification;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.AdminArticleItem;
import com.devconnect.dto.AuthoredArticleItem;
import com.devconnect.dto.ArticleDetails;
import com.devconnect.dto.ArticleDraft;
import com.devconnect.dto.ArticleEdit;
import com.devconnect.dto.RatingSummary;
import com.devconnect.dto.SnippetDraft;
import com.devconnect.dto.SolutionDraft;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.ArticleRepository;
import com.devconnect.repository.ArticleVersionRepository;
import com.devconnect.repository.CategoryRepository;
import com.devconnect.repository.EncounterRepository;
import com.devconnect.repository.RatingRepository;
import com.devconnect.repository.TagRepository;
import com.devconnect.repository.TransactionManager;
import com.devconnect.repository.VerificationRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Creates, views, lists, and edits knowledge articles after authorization.
 * Authors can list the articles they wrote. Administrators can list every article with status, author, and version.
 */
public final class ArticleService {

    static final String DRAFT_REQUIRED = "Article draft is required.";
    static final String EDIT_REQUIRED = "Article edit is required.";
    static final String CHANGE_NOTE_REQUIRED = "Change note is required.";
    static final String NO_CHANGES_MESSAGE = "No changes to save";
    static final String SOLUTION_REQUIRED = "Solution is required.";
    static final String SNIPPET_REQUIRED = "Code snippet is required.";
    static final String TAGS_REQUIRED = "At least one tag is required.";
    static final String NO_NEW_TAGS_MESSAGE = "No new tags to add";
    private static final int UNSAVED_ID = 0;
    private static final int FIRST_VERSION = 1;
    private static final String CATEGORY_INVALID = ArticleValidator.CATEGORY_INVALID;
    private static final String ARTICLE_NOT_LOADED = "The article could not be loaded.";

    private final AccessPolicy accessPolicy;
    private final ArticleValidator articleValidator;
    private final ArticleRepository articles;
    private final TagRepository tags;
    private final CategoryRepository categories;
    private final ArticleVersionRepository articleVersions;
    private final VerificationRepository verifications;
    private final RatingRepository ratings;
    private final EncounterRepository encounters;
    private final TransactionManager transactionManager;
    private final ArticleRevisionWriter revisionWriter;
    private final Clock clock;

    public ArticleService(
            AccessPolicy accessPolicy,
            ArticleValidator articleValidator,
            ArticleRepository articles,
            TagRepository tags,
            CategoryRepository categories,
            ArticleVersionRepository articleVersions,
            VerificationRepository verifications,
            RatingRepository ratings,
            EncounterRepository encounters,
            TransactionManager transactionManager,
            ArticleRevisionWriter revisionWriter,
            Clock clock) {
        this.accessPolicy = Objects.requireNonNull(accessPolicy, "accessPolicy");
        this.articleValidator = Objects.requireNonNull(articleValidator, "articleValidator");
        this.articles = Objects.requireNonNull(articles, "articles");
        this.tags = Objects.requireNonNull(tags, "tags");
        this.categories = Objects.requireNonNull(categories, "categories");
        this.articleVersions = Objects.requireNonNull(articleVersions, "articleVersions");
        this.verifications = Objects.requireNonNull(verifications, "verifications");
        this.ratings = Objects.requireNonNull(ratings, "ratings");
        this.encounters = Objects.requireNonNull(encounters, "encounters");
        this.transactionManager = Objects.requireNonNull(transactionManager, "transactionManager");
        this.revisionWriter = Objects.requireNonNull(revisionWriter, "revisionWriter");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public Article createArticle(User actor, ArticleDraft draft) {
        accessPolicy.requireAuthor(actor);
        ArticleDraft incoming = requireDraft(draft);
        articleValidator.validate(incoming);
        return transactionManager.inTransaction(() -> saveNewArticle(actor, incoming));
    }

    public ArticleDetails getArticleDetails(User actor, int articleId) {
        accessPolicy.requireAuthor(actor);
        Article article = articles.findById(articleId)
                .orElseThrow(() -> new NotFoundException("Article " + articleId + " was not found."));
        Optional<Verification> latestVerification = verifications.findLatest(articleId);
        List<ArticleVersion> versions = articleVersions.findByArticle(articleId);
        String authorName = article.author().fullName();
        List<String> contributorNames = article.contributors().stream().map(User::fullName).toList();
        RatingSummary ratingSummary = ratings.summaryFor(articleId);
        int encounterCount = encounters.countFor(articleId);
        return new ArticleDetails(
                article,
                authorName,
                contributorNames,
                latestVerification,
                versions,
                ratingSummary,
                encounterCount);
    }

    public Article editArticle(User actor, int articleId, ArticleEdit edit, String changeNote) {
        accessPolicy.requireAuthor(actor);
        ArticleEdit incoming = requireEdit(edit);
        Article current = articles.findById(articleId)
                .orElseThrow(() -> new NotFoundException("Article " + articleId + " was not found."));
        if (!hasChanges(current, incoming)) {
            throw new ValidationException(NO_CHANGES_MESSAGE);
        }
        String note = requireChangeNote(changeNote);
        return revisionWriter.saveRevision(current, actor, note, incoming);
    }

    public Article addSolution(User actor, int articleId, SolutionDraft draft, String changeNote) {
        accessPolicy.requireAuthor(actor);
        if (draft == null) {
            throw new ValidationException(SOLUTION_REQUIRED);
        }
        Article current = requireArticle(articleId);
        ArticleValidator.validateSolution(draft);
        String note = requireChangeNote(changeNote);
        return revisionWriter.saveRevision(
                current, actor, note, savedAt -> articles.addSolution(current.id(), toSolution(draft, actor, savedAt)));
    }

    public Article addSnippet(
            User actor, int articleId, int solutionId, SnippetDraft draft, String changeNote) {
        accessPolicy.requireAuthor(actor);
        if (draft == null) {
            throw new ValidationException(SNIPPET_REQUIRED);
        }
        Article current = requireArticle(articleId);
        requireSolutionInArticle(current, solutionId);
        ArticleValidator.validateSnippet(draft);
        String note = requireChangeNote(changeNote);
        return revisionWriter.saveRevision(
                current, actor, note, savedAt -> articles.addSnippet(solutionId, toSnippet(draft)));
    }

    public Article editSolution(
            User actor, int articleId, int solutionId, String title, String explanation, String changeNote) {
        accessPolicy.requireAuthor(actor);
        Article current = requireArticle(articleId);
        Solution existing = requireSolutionInArticle(current, solutionId);
        Solution updated = new Solution(
                existing.id(), title, explanation, existing.createdBy(), existing.createdAt(), existing.snippets());
        if (updated.title().equals(existing.title()) && updated.explanation().equals(existing.explanation())) {
            throw new ValidationException(NO_CHANGES_MESSAGE);
        }
        String note = requireChangeNote(changeNote);
        return revisionWriter.saveRevision(current, actor, note, savedAt -> articles.updateSolution(updated));
    }

    public Article addTags(User actor, int articleId, List<String> tagNames, String changeNote) {
        accessPolicy.requireAuthor(actor);
        List<String> nonBlank = collectNonBlankTags(tagNames);
        Article current = requireArticle(articleId);
        List<String> newTags = filterNewUniqueTags(current, nonBlank);
        String note = requireChangeNote(changeNote);
        return revisionWriter.saveRevision(current, actor, note, savedAt -> attachTags(current.id(), newTags));
    }

    public List<ArticleVersion> listVersions(User actor, int articleId) {
        accessPolicy.requireAuthor(actor);
        requireArticle(articleId);
        return articleVersions.findByArticle(articleId);
    }

    public ArticleVersion getVersion(User actor, int articleId, int versionNumber) {
        accessPolicy.requireAuthor(actor);
        requireArticle(articleId);
        return articleVersions.find(articleId, versionNumber)
                .orElseThrow(() -> new NotFoundException(
                        "Version " + versionNumber + " was not found."));
    }

    public List<AuthoredArticleItem> listByAuthor(User actor) {
        accessPolicy.requireAuthor(actor);
        return articles.findByAuthor(actor.id());
    }

    public List<AdminArticleItem> listAll(User actor) {
        accessPolicy.requireAdmin(actor);
        return articles.findAll();
    }

    private Article saveNewArticle(User actor, ArticleDraft draft) {
        Category category = requireCategory(draft.categoryId());
        LocalDateTime savedAt = LocalDateTime.now(clock);
        Article unsaved = newUnsavedArticle(actor, draft, category, savedAt);
        int articleId = articles.insert(unsaved);
        return articles.findById(articleId).orElseThrow(() -> new DataAccessException(ARTICLE_NOT_LOADED));
    }

    private Article newUnsavedArticle(
            User actor, ArticleDraft draft, Category category, LocalDateTime savedAt) {
        return new Article(
                UNSAVED_ID,
                draft.title(),
                category,
                draft.problemDescription(),
                draft.environment(),
                draft.rootCause(),
                draft.troubleshootingSteps(),
                VerificationStatus.UNVERIFIED,
                actor,
                FIRST_VERSION,
                savedAt,
                savedAt,
                toSolutions(draft.solutions(), actor, savedAt),
                resolveTags(draft.tags()),
                Set.of());
    }

    private List<Solution> toSolutions(List<SolutionDraft> drafts, User actor, LocalDateTime savedAt) {
        List<Solution> solutions = new ArrayList<>();
        for (SolutionDraft draft : drafts) {
            solutions.add(toSolution(draft, actor, savedAt));
        }
        return solutions;
    }

    private static Solution toSolution(SolutionDraft draft, User actor, LocalDateTime savedAt) {
        return new Solution(
                UNSAVED_ID,
                draft.title(),
                draft.explanation(),
                actor,
                savedAt,
                toSnippets(draft.snippets()));
    }

    private static List<CodeSnippet> toSnippets(List<SnippetDraft> drafts) {
        List<CodeSnippet> snippets = new ArrayList<>();
        for (SnippetDraft draft : drafts) {
            snippets.add(toSnippet(draft));
        }
        return snippets;
    }

    private static CodeSnippet toSnippet(SnippetDraft draft) {
        return new CodeSnippet(UNSAVED_ID, draft.language(), draft.codeText(), draft.explanation());
    }

    private static Solution requireSolutionInArticle(Article current, int solutionId) {
        return current.solutions().stream()
                .filter(solution -> solution.id() == solutionId)
                .findFirst()
                .orElseThrow(() -> new NotFoundException("Solution " + solutionId + " was not found."));
    }

    private static List<String> collectNonBlankTags(List<String> tagNames) {
        if (tagNames == null) {
            throw new ValidationException(TAGS_REQUIRED);
        }
        Map<String, String> uniqueTags = new LinkedHashMap<>();
        for (String tagName : tagNames) {
            if (tagName == null || tagName.isBlank()) {
                continue;
            }
            uniqueTags.putIfAbsent(Tag.normalize(tagName), tagName.trim());
        }
        if (uniqueTags.isEmpty()) {
            throw new ValidationException(TAGS_REQUIRED);
        }
        return List.copyOf(uniqueTags.values());
    }

    private static List<String> filterNewUniqueTags(Article current, List<String> tagNames) {
        Set<String> attached = new LinkedHashSet<>();
        for (Tag tag : current.tags()) {
            attached.add(Tag.normalize(tag.name()));
        }
        List<String> newTags = new ArrayList<>();
        for (String tagName : tagNames) {
            if (!attached.contains(Tag.normalize(tagName))) {
                newTags.add(tagName);
            }
        }
        if (newTags.isEmpty()) {
            throw new ValidationException(NO_NEW_TAGS_MESSAGE);
        }
        return newTags;
    }

    private void attachTags(int articleId, List<String> tagNames) {
        for (String tagName : tagNames) {
            Tag saved = tags.findOrCreate(tagName);
            articles.addTag(articleId, saved);
        }
    }

    private List<Tag> resolveTags(List<String> tagNames) {
        List<Tag> resolved = new ArrayList<>();
        for (String tagName : tagNames) {
            if (tagName == null || tagName.isBlank()) {
                continue;
            }
            resolved.add(tags.findOrCreate(tagName));
        }
        return resolved;
    }

    private Article requireArticle(int articleId) {
        return articles.findById(articleId)
                .orElseThrow(() -> new NotFoundException("Article " + articleId + " was not found."));
    }

    private Category requireCategory(Integer categoryId) {
        return categories.findById(categoryId).orElseThrow(() -> new ValidationException(CATEGORY_INVALID));
    }

    private static ArticleDraft requireDraft(ArticleDraft draft) {
        if (draft == null) {
            throw new ValidationException(DRAFT_REQUIRED);
        }
        return draft;
    }

    private static ArticleEdit requireEdit(ArticleEdit edit) {
        if (edit == null) {
            throw new ValidationException(EDIT_REQUIRED);
        }
        return edit;
    }

    private static String requireChangeNote(String changeNote) {
        if (changeNote == null || changeNote.isBlank()) {
            throw new ValidationException(CHANGE_NOTE_REQUIRED);
        }
        return changeNote.trim();
    }

    private static boolean hasChanges(Article current, ArticleEdit incoming) {
        return !current.title().equals(incoming.title())
                || !current.problemDescription().equals(incoming.problemDescription())
                || !current.environment().equals(incoming.environment())
                || !current.rootCause().equals(incoming.rootCause())
                || !current.troubleshootingSteps().equals(incoming.troubleshootingSteps());
    }
}
