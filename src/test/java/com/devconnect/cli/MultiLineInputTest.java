package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MultiLineInputTest {

    @Test
    void singleLineEndingWithEndIsReturnedUnchanged() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("SELECT 1;", "END");

        String codeText = MultiLineInput.readMultiLineCode(console);

        assertEquals("SELECT 1;", codeText);
        assertTrue(console.capturedOutput().contains(MultiLineInput.CODE_PROMPT));
    }

    @Test
    void multipleLinesPreserveIndentationAndInternalBlankLines() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                "BEGIN",
                "    UPDATE accounts SET locked = 1;",
                "",
                "    COMMIT;",
                "END");

        String codeText = MultiLineInput.readMultiLineCode(console);

        assertEquals("BEGIN\n    UPDATE accounts SET locked = 1;\n\n    COMMIT;", codeText);
    }

    @Test
    void sqlEndSemicolonAndLowercaseEndDoNotTerminateEntry() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("END;", "end", "SELECT 1;", "END");

        String codeText = MultiLineInput.readMultiLineCode(console);

        assertEquals("END;\nend\nSELECT 1;", codeText);
    }

    @Test
    void blankCodeIsRejectedAndTheSnippetPromptIsRepeated() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("END", "SELECT 1;", "END");

        String codeText = MultiLineInput.readMultiLineCode(console);

        assertEquals("SELECT 1;", codeText);
        assertTrue(console.capturedOutput().contains(MultiLineInput.CODE_REQUIRED));
    }

    @Test
    void cancelDuringSnippetEntryAbortsWithoutReturningCode() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("SELECT 1;", "/cancel");

        assertThrows(InputCancel.CancelledInputException.class, () -> MultiLineInput.readMultiLineCode(console));
    }
}
