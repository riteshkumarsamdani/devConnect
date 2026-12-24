package com.devconnect.domain;

import com.devconnect.exception.ValidationException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Knowledge-article aggregate. Owns authorship, verification, rating eligibility, contributors, and version numbering.
 */
public final class Article {

    private static final int FIRST_VERSION = 1;

    private final int id;
    private final String title;
    private final Category category;
    private final String problemDescription;
    private final String environment;
    private final String rootCause;
    private final String troubleshootingSteps;
    private VerificationStatus status;
    private final User author;
    private final int currentVersion;
    private final LocalDateTime createdAt;
    private final LocalDateTime updatedAt;
    private final List<Solution> solutions;
    private final List<Tag> tags;
    private final Set<User> contributors;

    public Article(
            int id,
            String title,
            Category category,
            String problemDescription,
            String environment,
            String rootCause,
            String troubleshootingSteps,
            VerificationStatus status,
            User author,
            int currentVersion,
            LocalDateTime createdAt,
            LocalDateTime updatedAt,
            List<Solution> solutions,
            List<Tag> tags,
            Set<User> contributors) {
        this.id = requireNonNegativeId(id);
        this.title = requireText(title, "Article title is required.");
        this.category = requireCategory(category);
        this.problemDescription = requireText(problemDescription, "Problem description is required.");
        this.environment = optionalText(environment);
        this.rootCause = optionalText(rootCause);
        this.troubleshootingSteps = requireText(troubleshootingSteps, "Troubleshooting steps are required.");
        this.status = requireStatus(status);
        this.author = requireAuthor(author);
        this.currentVersion = requireVersion(currentVersion);
        this.createdAt = requireTime(createdAt, "Article creation time is required.");
        this.updatedAt = requireTime(updatedAt, "Article update time is required.");
        this.solutions = copySolutions(solutions);
        this.tags = copyTags(tags);
        this.contributors = copyContributors(contributors, this.author);
    }

    public int id() {
        return id;
    }

    public String title() {
        return title;
    }

    public Category category() {
        return category;
    }

    public String problemDescription() {
        return problemDescription;
    }

    public String environment() {
        return environment;
    }

    public String rootCause() {
        return rootCause;
    }

    public String troubleshootingSteps() {
        return troubleshootingSteps;
    }

    public VerificationStatus status() {
        return status;
    }

    public User author() {
        return author;
    }

    public int currentVersion() {
        return currentVersion;
    }

    public LocalDateTime createdAt() {
        return createdAt;
    }

    public LocalDateTime updatedAt() {
        return updatedAt;
    }

    public List<Solution> solutions() {
        return solutions;
    }

    public List<Tag> tags() {
        return tags;
    }

    public Set<User> contributors() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(contributors));
    }

    public boolean isAuthoredBy(User user) {
        return user != null && author.sameIdentityAs(user);
    }

    /**
     * Whether {@code user} is eligible to perform verification on this article.
     * Eligibility depends on reviewer role and authorship, not on the current status,
     * because a reviewer may re-verify or return a verified article to unverified.
     */
    public boolean canBeVerifiedBy(User user) {
        return user != null && user.isReviewer() && !isAuthoredBy(user);
    }

    public boolean canBeRatedBy(User user) {
        return user != null && user.canAuthor() && !isAuthoredBy(user);
    }

    public void resetToUnverified() {
        this.status = VerificationStatus.UNVERIFIED;
    }

    public void addContributor(User contributor) {
        if (contributor == null) {
            throw new ValidationException("Contributor is required.");
        }
        if (isAuthoredBy(contributor)) {
            throw new ValidationException("The article author cannot be added as a contributor.");
        }
        contributors.add(contributor);
    }

    /**
     * Version numbers start at 1 and increase by one with no gaps.
     */
    public int nextVersionNumber() {
        return currentVersion + 1;
    }

    /**
     * Returns a copy with revised body text, the next version number, and {@code UNVERIFIED} status.
     * Identity, authorship, category, solutions, tags, and contributors stay unchanged.
     */
    public Article withRevisedContent(
            String title,
            String problemDescription,
            String environment,
            String rootCause,
            String troubleshootingSteps,
            LocalDateTime updatedAt) {
        return new Article(
                id,
                title,
                category,
                problemDescription,
                environment,
                rootCause,
                troubleshootingSteps,
                VerificationStatus.UNVERIFIED,
                author,
                nextVersionNumber(),
                createdAt,
                updatedAt,
                solutions,
                tags,
                contributors);
    }

    private static List<Solution> copySolutions(List<Solution> solutions) {
        if (solutions == null || solutions.isEmpty()) {
            throw new ValidationException("An article requires at least one solution.");
        }
        if (solutions.stream().anyMatch(Objects::isNull)) {
            throw new ValidationException("Article solutions cannot contain a missing solution.");
        }
        return List.copyOf(solutions);
    }

    private static List<Tag> copyTags(List<Tag> tags) {
        if (tags == null) {
            return List.of();
        }
        if (tags.stream().anyMatch(Objects::isNull)) {
            throw new ValidationException("Article tags cannot contain a missing tag.");
        }
        List<Tag> uniqueTags = new ArrayList<>();
        for (Tag tag : tags) {
            boolean alreadyPresent = uniqueTags.stream()
                    .anyMatch(existing -> Tag.normalize(existing.name()).equals(Tag.normalize(tag.name())));
            if (!alreadyPresent) {
                uniqueTags.add(tag);
            }
        }
        return List.copyOf(uniqueTags);
    }

    private static Set<User> copyContributors(Set<User> contributors, User author) {
        Set<User> copy = new LinkedHashSet<>();
        if (contributors == null) {
            return copy;
        }
        for (User contributor : contributors) {
            if (contributor == null) {
                throw new ValidationException("Article contributors cannot contain a missing user.");
            }
            if (author.sameIdentityAs(contributor)) {
                throw new ValidationException("The article author cannot be added as a contributor.");
            }
            copy.add(contributor);
        }
        return copy;
    }

    private static User requireAuthor(User author) {
        if (author == null) {
            throw new ValidationException("Article author is required.");
        }
        return author;
    }

    private static Category requireCategory(Category category) {
        if (category == null) {
            throw new ValidationException("Article category is required.");
        }
        return category;
    }

    private static VerificationStatus requireStatus(VerificationStatus status) {
        if (status == null) {
            throw new ValidationException("Verification status is required.");
        }
        return status;
    }

    private static int requireVersion(int currentVersion) {
        if (currentVersion < FIRST_VERSION) {
            throw new ValidationException("Article version must start at 1.");
        }
        return currentVersion;
    }

    private static LocalDateTime requireTime(LocalDateTime value, String message) {
        if (value == null) {
            throw new ValidationException(message);
        }
        return value;
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(message);
        }
        return value.trim();
    }

    private static String optionalText(String value) {
        if (value == null) {
            return "";
        }
        return value.trim();
    }

    private static int requireNonNegativeId(int id) {
        if (id < 0) {
            throw new ValidationException("Article id cannot be negative.");
        }
        return id;
    }
}
