package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class InputCancelTest {

    @Test
    void cancelAndBackTokensAreRecognizedIgnoringCaseAndSurroundingSpaces() {
        assertTrue(InputCancel.isCancel("/cancel"));
        assertTrue(InputCancel.isCancel("/back"));
        assertTrue(InputCancel.isCancel("/CANCEL"));
        assertTrue(InputCancel.isCancel("/Back"));
        assertTrue(InputCancel.isCancel("  /cancel  "));
        assertTrue(InputCancel.isCancel("\t/back\t"));
    }

    @Test
    void ordinaryTextBlankAndNullAreNotCancelTokens() {
        assertFalse(InputCancel.isCancel("cancel"));
        assertFalse(InputCancel.isCancel("back"));
        assertFalse(InputCancel.isCancel("please cancel later"));
        assertFalse(InputCancel.isCancel(""));
        assertFalse(InputCancel.isCancel("   "));
        assertFalse(InputCancel.isCancel(null));
    }
}
