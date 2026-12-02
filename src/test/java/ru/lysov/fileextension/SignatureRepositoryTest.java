package ru.lysov.fileextension;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SignatureRepositoryTest {
    /** Проверяет сценарий, указанный в имени теста. */
    @Test
    void hasNineTypesAndThirteenRulesWithEightByteHeader() {
        SignatureRepository repository = new SignatureRepository();
        assertEquals(9, repository.getTypes().size());
        assertEquals(13, repository.getSignatures().size());
        assertEquals(8, repository.getRequiredLength());
        assertThrows(UnsupportedOperationException.class, () -> repository.getTypes().clear());
    }

    /** Проверяет сценарий, указанный в имени теста. */
    @Test
    void rejectsConflictingDescriptionsOfSameIdentifier() {
        FileType first = new FileType("png", "PNG", List.of(".png"));
        FileType other = new FileType("png", "Other", List.of(".bad"));
        assertThrows(IllegalArgumentException.class, () -> new SignatureRepository(List.of(
                new FileSignature(first, new byte[]{1}, 0),
                new FileSignature(other, new byte[]{2}, 0))));
    }

    /** Проверяет сценарий, указанный в имени теста. */
    @Test
    void rejectsEmptyDatabaseAndUnboundedRead() {
        assertThrows(IllegalArgumentException.class, () -> new SignatureRepository(List.of()));
        FileType type = new FileType("a", "A", List.of(".a"));
        assertThrows(IllegalArgumentException.class, () -> new SignatureRepository(List.of(
                new FileSignature(type, new byte[]{1}, 1024 * 1024))));
    }

    /** Проверяет сценарий, указанный в имени теста. */
    @Test
    void validatesExtensionsAndPreservesBothJpegVariants() {
        FileType jpeg = new FileType("jpeg", "JPEG", List.of(".jpg", ".jpeg"));
        assertTrue(jpeg.acceptsExtension(".JPEG"));
        assertEquals(".jpg", jpeg.getPreferredExtension());
        assertThrows(IllegalArgumentException.class,
                () -> new FileType("a", "A", List.of("../bad")));
        assertThrows(IllegalArgumentException.class,
                () -> new FileType("a", "A", List.of(".a", ".A")));
    }
}
