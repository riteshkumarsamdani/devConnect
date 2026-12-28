package com.devconnect.app;

import com.devconnect.cli.ActivationFlow;
import com.devconnect.cli.AdminFlows;
import com.devconnect.cli.AllArticlesFlow;
import com.devconnect.cli.ArticleView;
import com.devconnect.cli.CategoriesFlow;
import com.devconnect.cli.ChangePasswordFlow;
import com.devconnect.cli.ChangeRoleFlow;
import com.devconnect.cli.ConsoleIO;
import com.devconnect.cli.AuthoringFlows;
import com.devconnect.cli.CreateArticleFlow;
import com.devconnect.cli.EditArticleFlow;
import com.devconnect.cli.FrequentProblemsFlow;
import com.devconnect.cli.MainMenuFactory;
import com.devconnect.cli.ManageCategoriesFlow;
import com.devconnect.cli.MyArticlesFlow;
import com.devconnect.cli.OpenArticleFlow;
import com.devconnect.cli.ReviewQueueFlow;
import com.devconnect.cli.ResetPasswordFlow;
import com.devconnect.cli.ReviewerFlows;
import com.devconnect.cli.SearchFlow;
import com.devconnect.cli.SummaryFlow;
import com.devconnect.cli.UserListFlow;
import com.devconnect.cli.VerifyArticleFlow;
import com.devconnect.cli.VersionHistoryFlow;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.DatabaseInitializer;
import com.devconnect.infra.JdbcTransactionManager;
import com.devconnect.infra.SqlExecutor;
import com.devconnect.repository.ArticleRepository;
import com.devconnect.repository.ArticleVersionRepository;
import com.devconnect.repository.CategoryRepository;
import com.devconnect.repository.ContributorRepository;
import com.devconnect.repository.EncounterRepository;
import com.devconnect.repository.RatingRepository;
import com.devconnect.repository.ReportRepository;
import com.devconnect.repository.TagRepository;
import com.devconnect.repository.TransactionManager;
import com.devconnect.repository.UserRepository;
import com.devconnect.repository.SearchRepository;
import com.devconnect.repository.VerificationRepository;
import com.devconnect.repository.sqlite.SqliteArticleRepository;
import com.devconnect.repository.sqlite.SqliteArticleVersionRepository;
import com.devconnect.repository.sqlite.SqliteCategoryRepository;
import com.devconnect.repository.sqlite.SqliteContributorRepository;
import com.devconnect.repository.sqlite.SqliteEncounterRepository;
import com.devconnect.repository.sqlite.SqliteRatingRepository;
import com.devconnect.repository.sqlite.SqliteReportRepository;
import com.devconnect.repository.sqlite.SqliteTagRepository;
import com.devconnect.repository.sqlite.SqliteUserRepository;
import com.devconnect.repository.sqlite.SqliteSearchRepository;
import com.devconnect.repository.sqlite.SqliteVerificationRepository;
import com.devconnect.service.AccessPolicy;
import com.devconnect.service.ArticleRevisionWriter;
import com.devconnect.service.ArticleService;
import com.devconnect.service.ArticleValidator;
import com.devconnect.service.AuthService;
import com.devconnect.service.CategoryService;
import com.devconnect.service.DemoDataService;
import com.devconnect.service.EncounterService;
import com.devconnect.service.RatingService;
import com.devconnect.service.ReportService;
import com.devconnect.service.SearchService;
import com.devconnect.service.VerificationService;
import com.devconnect.service.PasswordHasher;
import com.devconnect.service.Pbkdf2PasswordHasher;
import com.devconnect.service.SessionContext;
import com.devconnect.service.UserAdminService;
import java.time.Clock;
import java.util.Objects;

/**
 * Composition root that builds shared persistence, session, authentication, authorization, and article collaborators.
 */
public final class AppContext implements AutoCloseable {

    private final ConnectionProvider connectionProvider;
    private final DatabaseInitializer databaseInitializer;
    private final TransactionManager transactionManager;
    private final UserRepository users;
    private final CategoryRepository categories;
    private final TagRepository tags;
    private final ArticleRepository articles;
    private final ArticleVersionRepository articleVersions;
    private final ContributorRepository contributors;
    private final VerificationRepository verifications;
    private final RatingRepository ratings;
    private final EncounterRepository encounters;
    private final SearchRepository searches;
    private final ReportRepository reports;
    private final SessionContext session;
    private final AuthService authService;
    private final DemoDataService demoDataService;
    private final AccessPolicy accessPolicy;
    private final ArticleService articleService;
    private final RatingService ratingService;
    private final EncounterService encounterService;
    private final SearchService searchService;
    private final VerificationService verificationService;
    private final UserAdminService userAdminService;
    private final CategoryService categoryService;
    private final ReportService reportService;

    public AppContext() {
        this(new ConnectionProvider());
    }

    AppContext(ConnectionProvider connectionProvider) {
        this.connectionProvider = Objects.requireNonNull(connectionProvider, "connectionProvider");
        this.databaseInitializer = new DatabaseInitializer(connectionProvider);
        this.transactionManager = new JdbcTransactionManager(connectionProvider);
        SqlExecutor sqlExecutor = new SqlExecutor(connectionProvider);
        this.users = new SqliteUserRepository(sqlExecutor);
        this.categories = new SqliteCategoryRepository(sqlExecutor);
        SqliteTagRepository tagRepository = new SqliteTagRepository(sqlExecutor);
        this.tags = tagRepository;
        this.articles = new SqliteArticleRepository(sqlExecutor, tagRepository);
        this.articleVersions = new SqliteArticleVersionRepository(sqlExecutor);
        Clock clock = Clock.systemDefaultZone();
        this.contributors = new SqliteContributorRepository(sqlExecutor, clock);
        this.verifications = new SqliteVerificationRepository(sqlExecutor);
        this.ratings = new SqliteRatingRepository(sqlExecutor);
        this.encounters = new SqliteEncounterRepository(sqlExecutor);
        this.searches = new SqliteSearchRepository(sqlExecutor);
        this.reports = new SqliteReportRepository(sqlExecutor);
        this.session = new SessionContext();
        PasswordHasher passwordHasher = new Pbkdf2PasswordHasher();
        this.authService = new AuthService(users, passwordHasher, session);
        this.accessPolicy = new AccessPolicy();
        ArticleValidator articleValidator = new ArticleValidator(categories);
        ArticleRevisionWriter revisionWriter =
                new ArticleRevisionWriter(articles, articleVersions, contributors, transactionManager, clock);
        this.articleService = new ArticleService(
                accessPolicy,
                articleValidator,
                articles,
                tags,
                categories,
                articleVersions,
                verifications,
                ratings,
                encounters,
                transactionManager,
                revisionWriter,
                clock);
        this.ratingService = new RatingService(accessPolicy, articles, ratings, clock);
        this.encounterService = new EncounterService(accessPolicy, articles, encounters, clock);
        this.searchService = new SearchService(accessPolicy, searches);
        this.verificationService =
                new VerificationService(accessPolicy, articles, verifications, transactionManager, clock);
        this.demoDataService = new DemoDataService(
                users,
                passwordHasher,
                transactionManager,
                categories,
                articleService,
                verificationService,
                ratingService,
                encounters,
                clock);
        this.userAdminService = new UserAdminService(accessPolicy, users, passwordHasher);
        this.categoryService = new CategoryService(accessPolicy, categories);
        this.reportService = new ReportService(accessPolicy, reports);
    }

    public void initialize() {
        databaseInitializer.initialize();
    }

    public AuthService authService() {
        return authService;
    }

    public DemoDataService demoDataService() {
        return demoDataService;
    }

    public SessionContext session() {
        return session;
    }

    public ArticleService articleService() {
        return articleService;
    }

    public RatingService ratingService() {
        return ratingService;
    }

    public EncounterService encounterService() {
        return encounterService;
    }

    public SearchService searchService() {
        return searchService;
    }

    public VerificationService verificationService() {
        return verificationService;
    }

    public UserAdminService userAdminService() {
        return userAdminService;
    }

    public CategoryService categoryService() {
        return categoryService;
    }

    public ReportService reportService() {
        return reportService;
    }

    public MainMenuFactory mainMenuFactory(ConsoleIO console) {
        CreateArticleFlow createArticleFlow = new CreateArticleFlow(console, articleService, categoryService);
        EditArticleFlow editArticleFlow = new EditArticleFlow(console, articleService);
        VersionHistoryFlow versionHistoryFlow = new VersionHistoryFlow(console, articleService);
        ArticleView articleView = new ArticleView();
        OpenArticleFlow openArticleFlow = new OpenArticleFlow(
                console,
                articleService,
                articleView,
                editArticleFlow,
                versionHistoryFlow,
                ratingService,
                encounterService);
        SearchFlow searchFlow = new SearchFlow(console, searchService, categoryService, openArticleFlow);
        MyArticlesFlow myArticlesFlow = new MyArticlesFlow(console, articleService, openArticleFlow);
        FrequentProblemsFlow frequentProblemsFlow =
                new FrequentProblemsFlow(console, encounterService, categoryService, openArticleFlow);
        AuthoringFlows authoringFlows = new AuthoringFlows(
                searchFlow, createArticleFlow, openArticleFlow, myArticlesFlow, frequentProblemsFlow);
        VerifyArticleFlow verifyArticleFlow =
                new VerifyArticleFlow(console, articleService, verificationService, articleView);
        ReviewQueueFlow reviewQueueFlow =
                new ReviewQueueFlow(console, verificationService, verifyArticleFlow);
        CategoriesFlow categoriesFlow = new CategoriesFlow(console, categoryService);
        SummaryFlow summaryFlow = new SummaryFlow(console, reportService);
        ReviewerFlows reviewerFlows =
                new ReviewerFlows(reviewQueueFlow, verifyArticleFlow, categoriesFlow, summaryFlow);
        UserListFlow userListFlow = new UserListFlow(console, userAdminService);
        ChangeRoleFlow changeRoleFlow = new ChangeRoleFlow(console, userAdminService);
        ActivationFlow activationFlow = new ActivationFlow(console, userAdminService);
        ManageCategoriesFlow manageCategoriesFlow = new ManageCategoriesFlow(console, categoryService);
        AllArticlesFlow allArticlesFlow = new AllArticlesFlow(console, articleService);
        ChangePasswordFlow changePasswordFlow = new ChangePasswordFlow(console, authService);
        ResetPasswordFlow resetPasswordFlow = new ResetPasswordFlow(console, userAdminService);
        AdminFlows adminFlows = new AdminFlows(
                userListFlow,
                changeRoleFlow,
                activationFlow,
                manageCategoriesFlow,
                allArticlesFlow,
                summaryFlow,
                resetPasswordFlow,
                changePasswordFlow);
        return new MainMenuFactory(console, authService, authoringFlows, reviewerFlows, adminFlows);
    }

    TransactionManager transactionManager() {
        return transactionManager;
    }

    UserRepository users() {
        return users;
    }

    CategoryRepository categories() {
        return categories;
    }

    TagRepository tags() {
        return tags;
    }

    ArticleRepository articles() {
        return articles;
    }

    ArticleVersionRepository articleVersions() {
        return articleVersions;
    }

    ContributorRepository contributors() {
        return contributors;
    }

    VerificationRepository verifications() {
        return verifications;
    }

    RatingRepository ratings() {
        return ratings;
    }

    EncounterRepository encounters() {
        return encounters;
    }

    SearchRepository searches() {
        return searches;
    }

    ReportRepository reports() {
        return reports;
    }

    @Override
    public void close() {
        connectionProvider.close();
    }
}
