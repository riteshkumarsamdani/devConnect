package com.devconnect.repository.sqlite;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.exception.DataAccessException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Optional;

/**
 * Shared SQLite row mapping for display users, roles, timestamps, and rating averages.
 */
final class SqliteRowMappers {

    private static final int ACTIVE_FLAG = 1;
    private static final double RATING_SCALE = 10.0;

    private SqliteRowMappers() {
    }

    static User displayUser(ResultSet resultSet) throws SQLException {
        return displayUser(resultSet, "id", "");
    }

    static User prefixedDisplayUser(ResultSet resultSet, String prefix) throws SQLException {
        return displayUser(resultSet, prefix + "id", prefix);
    }

    static User displayUser(ResultSet resultSet, String idColumn, String prefix) throws SQLException {
        return User.forDisplay(
                resultSet.getInt(idColumn),
                resultSet.getString(prefix + "full_name"),
                resultSet.getString(prefix + "username"),
                resultSet.getString(prefix + "email"),
                roleFrom(resultSet.getString(prefix + "role")),
                resultSet.getInt(prefix + "is_active") == ACTIVE_FLAG);
    }

    static VerificationStatus statusFrom(String storedStatus) {
        try {
            return VerificationStatus.valueOf(storedStatus);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new DataAccessException("A stored article status is invalid.", exception);
        }
    }

    static Role roleFrom(String storedRole) {
        try {
            return Role.valueOf(storedRole);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new DataAccessException("A stored user role is invalid.", exception);
        }
    }

    static String storedTime(LocalDateTime time) {
        return time.toString();
    }

    static LocalDateTime timeFrom(String storedTime, String failureMessage) {
        try {
            return LocalDateTime.parse(storedTime);
        } catch (DateTimeParseException | NullPointerException exception) {
            throw new DataAccessException(failureMessage, exception);
        }
    }

    static Optional<Double> averageRating(int ratingCount, double average) {
        if (ratingCount == 0) {
            return Optional.empty();
        }
        return Optional.of(roundedRating(average));
    }

    static double roundedRating(double average) {
        return Math.round(average * RATING_SCALE) / RATING_SCALE;
    }
}
