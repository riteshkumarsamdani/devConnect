package com.devconnect.repository.memory;

import com.devconnect.domain.Tag;
import com.devconnect.repository.TagRepository;
import java.util.Objects;

public final class InMemoryTagRepository implements TagRepository {

    private final InMemoryStore store;

    public InMemoryTagRepository() {
        this(new InMemoryStore());
    }

    public InMemoryTagRepository(InMemoryStore store) {
        this.store = Objects.requireNonNull(store, "store");
    }

    @Override
    public Tag findOrCreate(String tagName) {
        String lookup = Tag.normalize(tagName);
        return store.tags.values().stream()
                .filter(tag -> Tag.normalize(tag.name()).equals(lookup))
                .findFirst()
                .orElseGet(() -> create(tagName));
    }

    private Tag create(String tagName) {
        Tag created = new Tag(store.tagIds.assign(0), tagName);
        store.tags.put(created.id(), created);
        return created;
    }
}
