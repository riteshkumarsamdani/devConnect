package com.devconnect.repository;

import com.devconnect.domain.Verification;
import java.util.Optional;

public interface VerificationRepository {

    Verification insert(Verification verification);

    Optional<Verification> findLatest(int articleId);
}
