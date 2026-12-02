package ru.lysov.fileextension;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.junit.jupiter.api.Assertions.*;

class ExtensionRestorerTest {
    @TempDir Path directory;
    private final ExtensionRestorer restorer = new ExtensionRestorer();

    /** Проверяет сценарий, указанный в имени теста. */
    @ParameterizedTest
    @CsvSource({"photo.old,photo.png", "data,data.png", ".config,.config.png",
            "a.b.old,a.b.png", "name.,name.png", "фото старое.jpg,фото старое.png"})
    void buildsNameInSameDirectory(String original, String expected) {
        assertEquals(directory.resolve(expected),
                restorer.buildTargetPath(directory.resolve(original), ".png"));
    }

    /** Проверяет сценарий, указанный в имени теста. */
    @Test
    void preservesBytesAndRemovesOnlyOldName() throws IOException {
        byte[] data = {0, 1, (byte) 255, 2};
        Path source = Files.write(directory.resolve("file"), data);
        Path target = directory.resolve("file.png");
        assertEquals(target, restorer.restore(source, target));
        assertFalse(Files.exists(source));
        assertArrayEquals(data, Files.readAllBytes(target));
    }

    /** Проверяет сценарий, указанный в имени теста. */
    @Test
    void doesNotOverwriteFileThatAppearedAfterTargetWasBuilt() throws IOException {
        Path source = Files.write(directory.resolve("file"), new byte[]{1});
        Path target = restorer.buildTargetPath(source, ".png");
        Files.write(target, new byte[]{2});
        assertThrows(FileAlreadyExistsException.class, () -> restorer.restore(source, target));
        assertArrayEquals(new byte[]{1}, Files.readAllBytes(source));
        assertArrayEquals(new byte[]{2}, Files.readAllBytes(target));
    }

    /** Проверяет сценарий, указанный в имени теста. */
    @Test
    void rejectsDanglingTargetLinkAndMissingSource() throws IOException {
        Path source = Files.write(directory.resolve("file"), new byte[]{1});
        Path target = Files.createSymbolicLink(directory.resolve("file.png"), directory.resolve("absent"));
        assertThrows(FileAlreadyExistsException.class, () -> restorer.restore(source, target));
        Files.delete(source);
        assertThrows(IOException.class, () -> restorer.restore(source, directory.resolve("new.png")));
    }

    /** Проверяет сценарий, указанный в имени теста. */
    @Test
    void keepsSamePathAndRejectsDifferentDirectory() throws IOException {
        Path source = Files.write(directory.resolve("file.png"), new byte[]{1});
        assertEquals(source, restorer.restore(source, source));
        assertThrows(IllegalArgumentException.class,
                () -> restorer.restore(source, directory.resolve("sub/file.png")));
    }
}
