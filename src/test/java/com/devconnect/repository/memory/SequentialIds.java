package com.devconnect.repository.memory;

import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.DuplicateException;
import com.devconnect.exception.ValidationException;
import java.util.HashSet;
import java.util.Set;

final class SequentialIds {

    private static final int FIRST_ID = 1;

    private final Set<Integer> assignedIds;
    private long nextId = FIRST_ID;

    SequentialIds() {
        this(Set.of());
    }

    SequentialIds(Set<Integer> assignedIds) {
        this.assignedIds = copyAssignedIds(assignedIds);
        for (int assignedId : this.assignedIds) {
            advanceNextIdBeyond(assignedId);
        }
    }

    int assign(int requestedId) {
        if (requestedId < 0) {
            throw new ValidationException("Id cannot be negative.");
        }
        if (requestedId == 0) {
            return nextAvailableId();
        }
        return assignExplicit(requestedId);
    }

    private int assignExplicit(int requestedId) {
        if (!assignedIds.add(requestedId)) {
            throw new DuplicateException("Id " + requestedId + " is already in use.");
        }
        advanceNextIdBeyond(requestedId);
        return requestedId;
    }

    private int nextAvailableId() {
        while (nextId <= Integer.MAX_VALUE) {
            int candidate = (int) nextId;
            nextId++;
            if (assignedIds.add(candidate)) {
                return candidate;
            }
        }
        throw new DataAccessException("No further positive id is available.");
    }

    private void advanceNextIdBeyond(int assignedId) {
        if (assignedId >= nextId) {
            nextId = assignedId + 1L;
        }
    }

    private static Set<Integer> copyAssignedIds(Set<Integer> assignedIds) {
        if (assignedIds == null) {
            throw new ValidationException("Assigned ids are required.");
        }
        Set<Integer> copy = new HashSet<>();
        for (Integer assignedId : assignedIds) {
            if (assignedId == null || assignedId < FIRST_ID) {
                throw new ValidationException("Assigned ids must be positive.");
            }
            copy.add(assignedId);
        }
        return copy;
    }
}
