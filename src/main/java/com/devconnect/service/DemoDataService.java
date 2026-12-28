package com.devconnect.service;

import com.devconnect.domain.Article;
import com.devconnect.domain.Category;
import com.devconnect.domain.Encounter;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.ArticleDraft;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.DuplicateException;
import com.devconnect.repository.CategoryRepository;
import com.devconnect.repository.EncounterRepository;
import com.devconnect.repository.TransactionManager;
import com.devconnect.repository.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Loads the four demo accounts plus four sample articles with a contributor edit,
 * verifications, ratings, and encounters dated relative to the load day.
 * A second load is refused when any demo username is already present.
 */
public final class DemoDataService {

    static final String ALREADY_LOADED_MESSAGE = "Demo data is already loaded";
    static final String MISSING_CATEGORY_PREFIX = "Required demo category was not found: ";

    private static final List<DemoUserSpec> DEMO_USERS = List.of(
            new DemoUserSpec("Ada Admin", "admin", "admin@devconnect.local", "admin-demo-123", Role.ADMIN),
            new DemoUserSpec("Rita Reviewer", "rita", "rita@devconnect.local", "rita-demo-123", Role.REVIEWER),
            new DemoUserSpec("Alice Dev", "alice", "alice@devconnect.local", "alice-demo-123", Role.DEVELOPER),
            new DemoUserSpec("Bob Dev", "bob", "bob@devconnect.local", "bob-demo-123", Role.DEVELOPER));

    private final UserRepository users;
    private final PasswordHasher passwordHasher;
    private final TransactionManager transactionManager;
    private final CategoryRepository categories;
    private final ArticleService articleService;
    private final VerificationService verificationService;
    private final RatingService ratingService;
    private final EncounterRepository encounters;
    private final Clock clock;

    public DemoDataService(
            UserRepository users,
            PasswordHasher passwordHasher,
            TransactionManager transactionManager,
            CategoryRepository categories,
            ArticleService articleService,
            VerificationService verificationService,
            RatingService ratingService,
            EncounterRepository encounters,
            Clock clock) {
        this.users = Objects.requireNonNull(users, "users");
        this.passwordHasher = Objects.requireNonNull(passwordHasher, "passwordHasher");
        this.transactionManager = Objects.requireNonNull(transactionManager, "transactionManager");
        this.categories = Objects.requireNonNull(categories, "categories");
        this.articleService = Objects.requireNonNull(articleService, "articleService");
        this.verificationService = Objects.requireNonNull(verificationService, "verificationService");
        this.ratingService = Objects.requireNonNull(ratingService, "ratingService");
        this.encounters = Objects.requireNonNull(encounters, "encounters");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Creates the four demo users and sample articles in one transaction and returns the usernames.
     * Passwords are hashed before storage and are not included in the result.
     */
    public List<String> load() {
        return transactionManager.inTransaction(this::seedDemoData);
    }

    private List<String> seedDemoData() {
        rejectIfAlreadyLoaded();
        Map<String, User> createdUsers = seedDemoUsers();
        seedDemoArticles(createdUsers, LocalDate.now(clock));
        return List.copyOf(createdUsers.keySet());
    }

    private Map<String, User> seedDemoUsers() {
        Map<String, User> createdUsers = new LinkedHashMap<>();
        for (DemoUserSpec spec : DEMO_USERS) {
            String passwordHash = hashPassword(spec.demoPassword());
            User saved = users.save(new User(
                    0,
                    spec.fullName(),
                    spec.username(),
                    spec.email(),
                    passwordHash,
                    spec.role(),
                    true));
            createdUsers.put(saved.username(), saved);
        }
        return createdUsers;
    }

    private void seedDemoArticles(Map<String, User> createdUsers, LocalDate today) {
        for (DemoArticles.DemoArticleSeed seed : DemoArticles.all()) {
            seedOneArticle(seed, createdUsers, today);
        }
    }

    private void seedOneArticle(
            DemoArticles.DemoArticleSeed seed, Map<String, User> createdUsers, LocalDate today) {
        Category category = requireCategory(seed.categoryName());
        User author = requireDemoUser(createdUsers, seed.authorUsername());
        Article created = articleService.createArticle(author, draftWithCategory(seed.draft(), category.id()));
        applyEdit(seed, createdUsers, created);
        applyVerification(seed, createdUsers, created);
        applyRatings(seed, createdUsers, created);
        applyEncounters(seed, createdUsers, created, today);
    }

    private void applyEdit(DemoArticles.DemoArticleSeed seed, Map<String, User> createdUsers, Article created) {
        if (seed.edit() == null) {
            return;
        }
        User editor = requireDemoUser(createdUsers, seed.editorUsername());
        articleService.editArticle(editor, created.id(), seed.edit(), seed.editChangeNote());
    }

    private void applyVerification(
            DemoArticles.DemoArticleSeed seed, Map<String, User> createdUsers, Article created) {
        if (seed.verifierUsername() == null) {
            return;
        }
        User verifier = requireDemoUser(createdUsers, seed.verifierUsername());
        verificationService.setStatus(
                verifier, created.id(), VerificationStatus.VERIFIED, seed.verificationNote());
    }

    private void applyRatings(
            DemoArticles.DemoArticleSeed seed, Map<String, User> createdUsers, Article created) {
        for (DemoArticles.RatingSeed ratingSeed : seed.ratings()) {
            User rater = requireDemoUser(createdUsers, ratingSeed.raterUsername());
            ratingService.rate(created.id(), rater, ratingSeed.score());
        }
    }

    private void applyEncounters(
            DemoArticles.DemoArticleSeed seed,
            Map<String, User> createdUsers,
            Article created,
            LocalDate today) {
        for (DemoArticles.EncounterSeed encounterSeed : seed.encounters()) {
            User actor = requireDemoUser(createdUsers, encounterSeed.username());
            encounters.addIfAbsent(new Encounter(
                    0, created.id(), actor, today.minusDays(encounterSeed.daysAgo())));
        }
    }

    private Category requireCategory(String categoryName) {
        return categories.findByName(categoryName)
                .orElseThrow(() -> new DataAccessException(MISSING_CATEGORY_PREFIX + categoryName));
    }

    private static User requireDemoUser(Map<String, User> createdUsers, String username) {
        User user = createdUsers.get(username);
        if (user == null) {
            throw new DataAccessException("Required demo user was not found: " + username);
        }
        return user;
    }

    private static ArticleDraft draftWithCategory(ArticleDraft draft, int categoryId) {
        return new ArticleDraft(
                draft.title(),
                categoryId,
                draft.problemDescription(),
                draft.environment(),
                draft.rootCause(),
                draft.troubleshootingSteps(),
                draft.tags(),
                draft.solutions());
    }

    private void rejectIfAlreadyLoaded() {
        for (DemoUserSpec spec : DEMO_USERS) {
            if (users.existsByUsername(spec.username())) {
                throw new DuplicateException(ALREADY_LOADED_MESSAGE);
            }
        }
    }

    private String hashPassword(String demoPassword) {
        char[] chars = demoPassword.toCharArray();
        try {
            return passwordHasher.hash(chars);
        } finally {
            Arrays.fill(chars, '\0');
        }
    }

    private record DemoUserSpec(
            String fullName, String username, String email, String demoPassword, Role role) {
    }
}
