package com.devconnect.repository.memory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.DuplicateException;
import com.devconnect.exception.ValidationException;

import org.junit.jupiter.api.Test;

class SequentialIdsTest {

    @Test
    void assignRejectsANegativeRequestedId() {
        SequentialIds ids = new SequentialIds();

        ValidationException exception = assertThrows(ValidationException.class, () -> ids.assign(-1));

        assertEquals("Id cannot be negative.", exception.getMessage());
    }

    @Test
    void generatedIdAdvancesPastAnExplicitPositiveId() {
        SequentialIds ids = new SequentialIds();

        int explicitId = ids.assign(7);
        int generatedId = ids.assign(0);

        assertEquals(7, explicitId);
        assertEquals(8, generatedId);
    }

    @Test
    void assignRejectsADuplicateExplicitId() {
        SequentialIds ids = new SequentialIds();
        ids.assign(3);

        DuplicateException exception = assertThrows(DuplicateException.class, () -> ids.assign(3));

        assertEquals("Id 3 is already in use.", exception.getMessage());
    }

    @Test
    void generatedIdSkipsAnAlreadyAssignedId() {
        SequentialIds ids = new SequentialIds();
        ids.assign(0);
        ids.assign(2);

        int generatedId = ids.assign(0);

        assertEquals(3, generatedId);
    }

    @Test
    void assigningMaxValueSucceeds() {
        SequentialIds ids = new SequentialIds();

        int maxId = ids.assign(Integer.MAX_VALUE);

        assertEquals(Integer.MAX_VALUE, maxId);
    }

    @Test
    void generatingAnIdAfterMaxValueThrows() {
        SequentialIds ids = new SequentialIds();
        ids.assign(Integer.MAX_VALUE);

        DataAccessException exception = assertThrows(DataAccessException.class, () -> ids.assign(0));

        assertEquals("No further positive id is available.", exception.getMessage());
    }

    @Test
    void unusedExplicitIdCanStillBeAssignedAfterGenerationIsExhausted() {
        SequentialIds ids = new SequentialIds();
        ids.assign(Integer.MAX_VALUE);
        assertThrows(DataAccessException.class, () -> ids.assign(0));

        int explicitId = ids.assign(1);

        assertEquals(1, explicitId);
        DuplicateException duplicate = assertThrows(
                DuplicateException.class,
                () -> ids.assign(Integer.MAX_VALUE));
        assertEquals("Id " + Integer.MAX_VALUE + " is already in use.", duplicate.getMessage());
    }
}
