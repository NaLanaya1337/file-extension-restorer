package ru.lysov.fileextension;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.junit.jupiter.api.Assertions.*;

class FileTypeDetectorTest {
    @TempDir Path directory;
    private final FileTypeDetector detector = new FileTypeDetector(new SignatureRepository());

    /** Проверяет сценарий, указанный в имени теста. */
    @ParameterizedTest
    @CsvSource({"png,89504E470D0A1A0A", "jpeg,FFD8FF", "gif,474946383761",
            "gif,474946383961", "bmp,424D", "pdf,255044462D", "zip,504B0304",
            "zip,504B0506", "zip,504B0708", "rar,526172211A0700",
            "rar,526172211A070100", "7z,377ABCAF271C", "gzip,1F8B"})
    void recognizesEachSignatureRegardlessOfFilename(String id, String hex) throws IOException {
        Path file = Files.write(directory.resolve("wrong.txt"), HexFormat.of().parseHex(hex));
        DetectionResult result = detector.detect(file);
        assertEquals(DetectionStatus.MATCHED, result.getStatus());
        assertEquals(id, result.getCandidates().get(0).getId());
    }

    /** Проверяет сценарий, указанный в имени теста. */
    @Test
    void returnsUnknownForEmptyShortAndUnrecognizedData() throws IOException {
        for (byte[] data : List.of(new byte[0], new byte[]{(byte) 0x89}, new byte[]{1, 2, 3})) {
            Path file = Files.write(directory.resolve("data.png"), data);
            assertEquals(DetectionStatus.UNKNOWN, detector.detect(file).getStatus());
        }
    }

    /** Проверяет сценарий, указанный в имени теста. */
    @Test
    void mergesRulesOfSameFormatAndDistinguishesDifferentFormats() throws IOException {
        FileType first = new FileType("a", "A", List.of(".a"));
        FileType same = new FileType("a", "A", List.of(".a"));
        FileType second = new FileType("b", "B", List.of(".b"));
        FileSignature rule = new FileSignature(first, new byte[]{1}, 0);
        Path file = Files.write(directory.resolve("data"), new byte[]{1, 2});
        FileTypeDetector unique = new FileTypeDetector(new SignatureRepository(List.of(rule,
                new FileSignature(same, new byte[]{1, 2}, 0))));
        assertEquals(DetectionStatus.MATCHED, unique.detect(file).getStatus());
        FileTypeDetector ambiguous = new FileTypeDetector(new SignatureRepository(List.of(rule,
                new FileSignature(second, new byte[]{2}, 1))));
        DetectionResult result = ambiguous.detect(file);
        assertEquals(DetectionStatus.AMBIGUOUS, result.getStatus());
        assertEquals(2, result.getCandidates().size());
        assertThrows(UnsupportedOperationException.class, () -> result.getCandidates().clear());
    }

    /** Проверяет сценарий, указанный в имени теста. */
    @Test
    void rejectsMissingFileDirectoryAndSymbolicLink() throws IOException {
        assertThrows(IOException.class, () -> detector.detect(directory.resolve("missing")));
        assertThrows(IOException.class, () -> detector.detect(directory));
        Path file = Files.write(directory.resolve("data"), new byte[]{1});
        Path link = Files.createSymbolicLink(directory.resolve("link"), file);
        assertThrows(IOException.class, () -> detector.detect(link));
    }

    /** Проверяет отказ в доступе отдельно от UNKNOWN на POSIX-системе. */
    @Test
    void unreadableFileIsReadError() throws IOException {
        org.junit.jupiter.api.Assumptions.assumeTrue(
                Files.getFileStore(directory).supportsFileAttributeView("posix"));
        Path source = Files.write(directory.resolve("unreadable"), new byte[]{1});
        var permissions = Files.getPosixFilePermissions(source);
        try {
            Files.setPosixFilePermissions(source, java.util.Set.of());
            org.junit.jupiter.api.Assumptions.assumeFalse(Files.isReadable(source));
            assertThrows(IOException.class, () -> detector.detect(source));
        } finally {
            Files.setPosixFilePermissions(source, permissions);
        }
    }
}
