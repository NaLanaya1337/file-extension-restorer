package ru.lysov.fileextension;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ConsoleApplicationTest {
    @TempDir Path directory;

    /**
     * Выполняет диалог на строковом вводе.
     * @param repository тестовая база
     * @param commands строки ответов
     * @return текст диалога
     */
    private String run(SignatureRepository repository, String commands) {
        StringWriter output = new StringWriter();
        new ConsoleApplication(repository, new BufferedReader(new StringReader(commands)),
                new PrintWriter(output, true)).run();
        return output.toString();
    }

    /** Проверяет сценарий, указанный в имени теста. */
    @Test
    void retriesMenuThenRenamesAndContinuesAfterReadError() throws IOException {
        Path source = Files.write(directory.resolve("фото.old"), HexFormat.of().parseHex("89504E470D0A1A0A"));
        String output = run(new SignatureRepository(), directory.resolve("missing") + "\n"
                + source + "\nabc\n999999999999999999999\n1\nда\n0\n");
        assertTrue(output.contains("Ошибка чтения"));
        assertTrue(output.contains("Неверный пункт"));
        assertTrue(output.contains("Файл переименован"));
        assertTrue(Files.exists(directory.resolve("фото.png")));
    }

    /** Проверяет сценарий, указанный в имени теста. */
    @Test
    void preservesUppercaseJpegAlias() throws IOException {
        Path source = Files.write(directory.resolve("photo.JPEG"), HexFormat.of().parseHex("FFD8FF"));
        String output = run(new SignatureRepository(), source + "\n1\n0\n");
        assertTrue(output.contains("Переименование не требуется"));
        assertTrue(Files.exists(source));
    }

    /** Проверяет сценарий, указанный в имени теста. */
    @Test
    void manualUnknownSelectionDoesNotChangeBytesOrClaimAutomaticMatch() throws IOException {
        Path source = Files.write(directory.resolve("unknown"), new byte[]{1, 2, 3});
        String output = run(new SignatureRepository(), source + "\n1\nда\n0\n");
        assertTrue(output.contains("UNKNOWN"));
        assertFalse(output.contains("MATCHED"));
        assertTrue(output.contains("не преобразует содержимое"));
        assertArrayEquals(new byte[]{1, 2, 3}, Files.readAllBytes(directory.resolve("unknown.png")));
    }

    /** Проверяет сценарий, указанный в имени теста. */
    @Test
    void manualAmbiguousSelectionShowsCandidatesAndPreservesStatus() throws IOException {
        FileType first = new FileType("a", "A", List.of(".a"));
        FileType second = new FileType("b", "B", List.of(".b"));
        SignatureRepository repository = new SignatureRepository(List.of(
                new FileSignature(first, new byte[]{1}, 0),
                new FileSignature(second, new byte[]{1}, 0)));
        Path source = Files.write(directory.resolve("ambiguous"), new byte[]{1});
        String output = run(repository, source + "\n2\nда\n0\n");
        assertTrue(output.contains("AMBIGUOUS"));
        assertTrue(output.contains(".a (кандидат)"));
        assertTrue(output.contains(".b (кандидат)"));
        assertFalse(output.contains("MATCHED"));
        assertTrue(Files.exists(directory.resolve("ambiguous.b")));
    }

    /** Проверяет сценарий, указанный в имени теста. */
    @Test
    void cancellationAndEndOfInputNeverRename() throws IOException {
        Path source = Files.write(directory.resolve("empty"), new byte[0]);
        for (String suffix : List.of("0\n0\n", "1\nнет\n0\n", "1\n", "")) {
            String output = run(new SignatureRepository(), source + "\n" + suffix);
            assertTrue(output.contains("Файл пуст"));
            assertTrue(Files.exists(source));
            assertFalse(output.contains("Файл переименован"));
        }
    }

    /** Проверяет сценарий, указанный в имени теста. */
    @Test
    void conflictLeavesBothFilesUntouched() throws IOException {
        Path source = Files.write(directory.resolve("file"), new byte[]{1});
        Path target = Files.write(directory.resolve("file.png"), new byte[]{2});
        String output = run(new SignatureRepository(), source + "\n1\n0\n");
        assertTrue(output.contains("Конфликт имени"));
        assertArrayEquals(new byte[]{1}, Files.readAllBytes(source));
        assertArrayEquals(new byte[]{2}, Files.readAllBytes(target));
    }

    /** Проверяет исчезновение источника после анализа, непосредственно перед перемещением. */
    @Test
    void reportsMoveFailureWithoutClaimingSuccess() throws IOException {
        Path source = Files.write(directory.resolve("vanishing"), new byte[]{1});
        StringWriter output = new StringWriter();
        BufferedReader input = new BufferedReader(new StringReader(source + "\n1\nда\n0\n")) {
            private int lines;

            /** Удаляет тестовый источник в момент подтверждения. */
            @Override
            public String readLine() throws IOException {
                String line = super.readLine();
                if (++lines == 3) {
                    Files.delete(source);
                }
                return line;
            }
        };
        new ConsoleApplication(new SignatureRepository(), input, new PrintWriter(output, true)).run();
        assertTrue(output.toString().contains("Ошибка переименования"));
        assertFalse(output.toString().contains("Файл переименован"));
        assertTrue(output.toString().contains("Работа завершена"));
    }
}
