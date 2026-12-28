package com.devconnect.repository;

import com.devconnect.domain.Tag;

public interface TagRepository {

    Tag findOrCreate(String tagName);
}
