package ru.lysov.fileextension;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Консольный сценарий: анализ, осознанный выбор и подтверждённое переименование. */
public final class ConsoleApplication {
    /** Журнал событий приложения. */
    private static final Logger LOGGER = LogManager.getLogger(ConsoleApplication.class);
    /** Проверенная база сигнатур. */
    private final SignatureRepository repository;
    /** Сервис анализа содержимого. */
    private final FileTypeDetector detector;
    /** Сервис изменения имени. */
    private final ExtensionRestorer restorer = new ExtensionRestorer();
    /** Поток ввода пользователя. */
    private final BufferedReader input;
    /** Поток сообщений диалога. */
    private final PrintWriter output;

    /**
     * Создаёт диалог с переданными потоками, что позволяет проверять меню в тестах.
     * @param repository проверенная база
     * @param input поток строк пользователя
     * @param output поток сообщений
     */
    ConsoleApplication(SignatureRepository repository, BufferedReader input, PrintWriter output) {
        this.repository = repository;
        this.detector = new FileTypeDetector(repository);
        this.input = input;
        this.output = output;
    }

    /**
     * Запускает приложение; ошибка базы не допускает перехода к анализу.
     * @param args аргументы командной строки (не используются)
     */
    public static void main(String[] args) {
        try {
            new ConsoleApplication(new SignatureRepository(),
                    new BufferedReader(new InputStreamReader(System.in)),
                    new PrintWriter(System.out, true)).run();
        } catch (IllegalArgumentException exception) {
            LOGGER.error("Ошибка базы; анализ заблокирован", exception);
            System.err.println("Не удалось загрузить базу: " + exception.getMessage());
        }
    }

    /** Выполняет цикл до команды выхода или окончания ввода. */
    void run() {
        output.println("Анализ и восстановление расширения файла");
        output.println("Совпадение сигнатуры не подтверждает целостность файла.");
        try {
            String line;
            while ((line = readLine("Путь к файлу (0 — выход): ")) != null) {
                if (line.strip().equals("0")) {
                    break;
                }
                processFile(line);
            }
        } catch (IOException exception) {
            LOGGER.error("Ошибка консольного ввода", exception);
            output.println("Ввод недоступен. Работа завершена.");
        }
        LOGGER.info("Приложение завершено");
        output.println("Работа завершена.");
        output.flush();
    }

    /**
     * Обрабатывает один путь; файловые ошибки возвращают пользователя в основной цикл.
     * @param line введённый путь
     * @throws IOException если недоступен консольный ввод
     */
    private void processFile(String line) throws IOException {
        Path source;
        DetectionResult result;
        try {
            source = parsePath(line);
            result = detector.detect(source);
            if (Files.size(source) == 0) {
                output.println("Файл пуст: данные отсутствуют.");
            }
        } catch (IOException | IllegalArgumentException | SecurityException exception) {
            LOGGER.error("Ошибка чтения файла: {}", exception.getMessage());
            output.println("Ошибка чтения файла: " + exception.getMessage());
            return;
        }
        showResult(source, result);
        Optional<String> selection = selectExtension(result);
        if (selection.isEmpty()) {
            LOGGER.info("status={} mode={} operation=CANCELLED", result.getStatus(), mode(result));
            return;
        }
        String extension = preserveAcceptedExtension(source, result, selection.get());
        LOGGER.info("status={} extension={} mode={}", result.getStatus(), extension, mode(result));
        renameWithConfirmation(source, extension);
    }

    /**
     * Разбирает путь и допускает внешние кавычки при вставке из проводника.
     * @param line строка пути
     * @return абсолютный нормализованный путь
     */
    private Path parsePath(String line) {
        String value = line.strip();
        if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
            value = value.substring(1, value.length() - 1);
        }
        if (value.isBlank()) {
            throw new IllegalArgumentException("Путь не введён");
        }
        return Path.of(value).toAbsolutePath().normalize();
    }

    /**
     * Выводит исходный результат анализа, независимо от будущего ручного выбора.
     * @param source исходный путь
     * @param result результат анализа
     */
    private void showResult(Path source, DetectionResult result) {
        output.println("Статус анализа: " + result.getStatus());
        result.getCandidates().forEach(type -> output.println("Кандидат: " + type.getName()));
        if (result.getCandidates().stream().anyMatch(type -> type.getId().equals("zip"))) {
            output.println("Обнаружен ZIP-контейнер. DOCX/XLSX/PPTX отдельно не распознаются.");
        }
        LOGGER.info("file={} status={} candidates={}", source, result.getStatus(),
                result.getCandidates().stream().map(FileType::getId).toList());
    }

    /**
     * Предлагает автоматическую рекомендацию или осознанный ручной выбор.
     * @param result неизменяемый результат анализа
     * @return выбранное расширение или отсутствие выбора
     * @throws IOException при ошибке консольного ввода
     */
    private Optional<String> selectExtension(DetectionResult result) throws IOException {
        if (result.isUnique()) {
            String extension = result.getCandidates().get(0).getPreferredExtension();
            output.println("Рекомендуется " + extension + "; допустимое текущее расширение сохранится.");
            output.println("1 — принять рекомендацию; 0 — оставить файл без изменений");
            return readChoice(1) == 1 ? Optional.of(extension) : Optional.empty();
        }
        output.println("Ручной выбор не определяет формат автоматически и не преобразует содержимое.");
        List<String> extensions = repository.getTypes().stream()
                .flatMap(type -> type.getExtensions().stream()).distinct().toList();
        showExtensions(extensions, result);
        int choice = readChoice(extensions.size());
        return choice == 0 ? Optional.empty() : Optional.of(extensions.get(choice - 1));
    }

    /**
     * Показывает список ручного выбора с отметками кандидатов.
     * @param extensions поддерживаемые расширения
     * @param result исходный результат анализа
     */
    private void showExtensions(List<String> extensions, DetectionResult result) {
        output.println("0 — оставить файл без изменений");
        for (int index = 0; index < extensions.size(); index++) {
            String extension = extensions.get(index);
            boolean candidate = result.getCandidates().stream()
                    .anyMatch(type -> type.acceptsExtension(extension));
            output.println((index + 1) + " — " + extension + (candidate ? " (кандидат)" : ""));
        }
    }

    /**
     * Сохраняет допустимый вариант и регистр расширения для однозначного результата.
     * @param source исходный файл
     * @param result результат анализа
     * @param selected выбранное расширение
     * @return расширение, используемое при построении пути
     */
    private String preserveAcceptedExtension(Path source, DetectionResult result, String selected) {
        String current = restorer.getExtension(source);
        if (result.isUnique() && result.getCandidates().get(0).acceptsExtension(current)) {
            return current;
        }
        return selected;
    }

    /**
     * Проверяет имя, запрашивает подтверждение и обрабатывает результат переименования.
     * @param source исходный путь
     * @param extension выбранное расширение
     * @throws IOException при ошибке консольного ввода
     */
    private void renameWithConfirmation(Path source, String extension) throws IOException {
        Path target = restorer.buildTargetPath(source, extension);
        if (source.equals(target)) {
            output.println("Расширение уже допустимо. Переименование не требуется.");
            LOGGER.info("operation=UNCHANGED file={}", source);
            return;
        }
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            reportConflict(target);
            return;
        }
        output.println("Исходное имя: " + source);
        output.println("Новое имя:    " + target);
        String answer = readLine("Переименовать? Введите да для подтверждения: ");
        if (answer == null || !answer.strip().equalsIgnoreCase("да")) {
            output.println("Переименование отменено.");
            LOGGER.info("operation=CANCELLED file={}", source);
            return;
        }
        performRename(source, target);
    }

    /**
     * Выполняет подтверждённую операцию и сообщает успех только после Files.move.
     * @param source исходный путь
     * @param target целевой путь
     */
    private void performRename(Path source, Path target) {
        try {
            Path renamed = restorer.restore(source, target);
            LOGGER.info("operation=RENAMED source={} target={}", source, renamed);
            output.println("Файл переименован: " + renamed);
        } catch (FileAlreadyExistsException exception) {
            reportConflict(target);
        } catch (IOException | IllegalArgumentException | SecurityException exception) {
            LOGGER.error("operation=FAILED source={} target={}", source, target, exception);
            output.println("Ошибка переименования: " + exception.getMessage());
        }
    }

    /**
     * Сообщает о занятом имени без повторного перемещения или удаления.
     * @param target занятый путь
     */
    private void reportConflict(Path target) {
        LOGGER.warn("operation=CONFLICT target={}", target);
        output.println("Конфликт имени: целевой путь занят. Файлы не изменены.");
    }

    /**
     * Повторяет запрос при неверном номере; окончание ввода равносильно отказу.
     * @param maximum последний допустимый пункт
     * @return номер пункта либо 0 при окончании ввода
     * @throws IOException при ошибке ввода
     */
    private int readChoice(int maximum) throws IOException {
        while (true) {
            String line = readLine("Выбор: ");
            if (line == null) {
                return 0;
            }
            try {
                int choice = Integer.parseInt(line.strip());
                if (choice >= 0 && choice <= maximum) {
                    return choice;
                }
            } catch (NumberFormatException ignored) {
            }
            output.println("Неверный пункт меню. Введите число от 0 до " + maximum + ".");
        }
    }

    /**
     * Показывает приглашение и читает строку.
     * @param prompt приглашение
     * @return строка или null при окончании ввода
     * @throws IOException при ошибке ввода
     */
    private String readLine(String prompt) throws IOException {
        output.print(prompt);
        output.flush();
        return input.readLine();
    }

    /**
     * Возвращает режим выбора для журнала, не меняя статус анализа.
     * @param result результат анализа
     * @return AUTOMATIC либо MANUAL
     */
    private String mode(DetectionResult result) {
        return result.isUnique() ? "AUTOMATIC" : "MANUAL";
    }
}
