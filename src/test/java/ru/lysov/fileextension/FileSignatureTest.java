package ru.lysov.fileextension;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FileSignatureTest {
    private final FileType type = new FileType("test", "Test", List.of(".test"));

    /** Проверяет сценарий, указанный в имени теста. */
    @Test
    void matchesAtOffsetAndRejectsShortOrDifferentData() {
        FileSignature signature = new FileSignature(type, new byte[]{1, 2}, 2);
        assertTrue(signature.matches(new byte[]{0, 0, 1, 2, 3}));
        assertFalse(signature.matches(new byte[]{0, 0, 1}));
        assertFalse(signature.matches(new byte[]{0, 0, 1, 3}));
        assertFalse(signature.matches(new byte[0]));
    }

    /** Проверяет сценарий, указанный в имени теста. */
    @Test
    void protectsSignatureFromExternalChanges() {
        byte[] bytes = {1, 2};
        FileSignature signature = new FileSignature(type, bytes, 0);
        bytes[0] = 9;
        signature.getBytes()[0] = 9;
        assertTrue(signature.matches(new byte[]{1, 2}));
    }

    /** Проверяет сценарий, указанный в имени теста. */
    @Test
    void rejectsInvalidRules() {
        assertThrows(IllegalArgumentException.class, () -> new FileSignature(type, new byte[0], 0));
        assertThrows(IllegalArgumentException.class, () -> new FileSignature(type, new byte[]{1}, -1));
        assertThrows(IllegalArgumentException.class,
                () -> new FileSignature(type, new byte[]{1}, Integer.MAX_VALUE));
    }
}
