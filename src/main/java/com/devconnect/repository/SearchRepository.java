package com.devconnect.repository;

import com.devconnect.dto.ArticleSummary;
import com.devconnect.dto.SearchCriteria;
import java.util.List;

public interface SearchRepository {

    List<ArticleSummary> search(SearchCriteria criteria);
}
