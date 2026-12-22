package com.devconnect.repository;

import com.devconnect.domain.User;
import java.util.List;

public interface ContributorRepository {

    void addIfAbsent(int articleId, int userId);

    List<User> findByArticle(int articleId);
}
