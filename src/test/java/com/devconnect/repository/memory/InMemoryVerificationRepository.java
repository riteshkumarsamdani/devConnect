package com.devconnect.repository.memory;

import com.devconnect.domain.Verification;
import com.devconnect.exception.DuplicateException;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.VerificationRepository;
import java.util.Comparator;
import java.util.Objects;
import java.util.Optional;

public final class InMemoryVerificationRepository implements VerificationRepository {

    private final InMemoryStore store;

    public InMemoryVerificationRepository() {
        this(new InMemoryStore());
    }

    public InMemoryVerificationRepository(InMemoryStore store) {
        this.store = Objects.requireNonNull(store, "store");
    }

    @Override
    public Verification insert(Verification verification) {
        Verification incoming = requireVerification(verification);
        if (incoming.id() > 0 && store.verifications.containsKey(incoming.id())) {
            throw new DuplicateException("Verification id " + incoming.id() + " is already in use.");
        }
        int verificationId = store.verificationIds.assign(incoming.id());
        Verification saved = new Verification(
                verificationId,
                incoming.articleId(),
                incoming.status(),
                incoming.reviewer(),
                incoming.note(),
                incoming.reviewedAt());
        store.verifications.put(verificationId, saved);
        return saved;
    }

    @Override
    public Optional<Verification> findLatest(int articleId) {
        return store.verifications.values().stream()
                .filter(verification -> verification.articleId() == articleId)
                .max(Comparator.comparing(Verification::reviewedAt).thenComparingInt(Verification::id));
    }

    private static Verification requireVerification(Verification verification) {
        if (verification == null) {
            throw new ValidationException("Verification is required.");
        }
        return verification;
    }
}
