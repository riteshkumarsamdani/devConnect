package com.devconnect.repository.memory;

import com.devconnect.domain.Article;
import com.devconnect.domain.ArticleVersion;
import com.devconnect.domain.Category;
import com.devconnect.domain.Encounter;
import com.devconnect.domain.Rating;
import com.devconnect.domain.Tag;
import com.devconnect.domain.User;
import com.devconnect.domain.Verification;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;

/**
 * Shared in-memory tables so related repositories can load a consistent article aggregate.
 */
public final class InMemoryStore {

    final Map<Integer, User> users = new LinkedHashMap<>();
    final SequentialIds userIds = new SequentialIds();

    final Map<Integer, Category> categories = new LinkedHashMap<>();
    final SequentialIds categoryIds = new SequentialIds();

    final Map<Integer, Tag> tags = new LinkedHashMap<>();
    final SequentialIds tagIds = new SequentialIds();

    final Map<Integer, Article> articles = new LinkedHashMap<>();
    final SequentialIds articleIds = new SequentialIds();
    final SequentialIds solutionIds = new SequentialIds();
    final SequentialIds snippetIds = new SequentialIds();

    final Map<Integer, ArticleVersion> versions = new LinkedHashMap<>();
    final SequentialIds versionIds = new SequentialIds();

    final Map<Integer, LinkedHashSet<Integer>> contributorIdsByArticle = new LinkedHashMap<>();

    final Map<Integer, Verification> verifications = new LinkedHashMap<>();
    final SequentialIds verificationIds = new SequentialIds();

    final Map<Integer, Rating> ratings = new LinkedHashMap<>();
    final SequentialIds ratingIds = new SequentialIds();

    final Map<Integer, Encounter> encounters = new LinkedHashMap<>();
    final SequentialIds encounterIds = new SequentialIds();
}
