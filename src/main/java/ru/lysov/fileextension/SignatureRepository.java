package ru.lysov.fileextension;

import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

/** Проверенная база форматов и правил; не зависит от пользовательского ввода. */
public final class SignatureRepository {
    /** Неизменяемый список различных форматов. */
    private final List<FileType> types;
    /** Неизменяемый список правил. */
    private final List<FileSignature> signatures;
    /** Предельный размер заголовка для защиты от ошибочной базы. */
    private static final int MAX_HEADER_SIZE = 1024 * 1024;

    /** Создаёт стандартную базу девяти форматов. */
    public SignatureRepository() {
        this(defaultSignatures());
    }

    /**
     * Создаёт проверенную базу, в том числе контролируемую базу для тестов.
     * @param signatures правила сопоставления
     * @throws IllegalArgumentException если база пуста или противоречива
     */
    public SignatureRepository(List<FileSignature> signatures) {
        if (signatures == null || signatures.isEmpty() || signatures.stream().anyMatch(java.util.Objects::isNull)) {
            throw new IllegalArgumentException("База сигнатур пуста или содержит пустые записи");
        }
        this.signatures = List.copyOf(signatures);
        this.types = signatures.stream().map(FileSignature::getType).distinct().toList();
        validate();
    }

    /** Проверяет согласованность описаний и разумный предел чтения заголовка. */
    private void validate() {
        for (FileSignature signature : signatures) {
            FileType type = signature.getType();
            FileType canonical = types.stream().filter(type::equals).findFirst().orElseThrow();
            if (!canonical.getName().equals(type.getName())
                    || !canonical.getExtensions().equals(type.getExtensions())) {
                throw new IllegalArgumentException("Разные описания одного формата: " + type.getId());
            }
            if (signature.getRequiredLength() > MAX_HEADER_SIZE) {
                throw new IllegalArgumentException("Правило требует заголовок более 1 МиБ");
            }
        }
    }

    /** @return неизменяемый список правил */
    public List<FileSignature> getSignatures() {
        return signatures;
    }

    /** @return неизменяемый список форматов */
    public List<FileType> getTypes() {
        return types;
    }

    /** @return наибольшая необходимая длина заголовка */
    public int getRequiredLength() {
        return signatures.stream().mapToInt(FileSignature::getRequiredLength).max().orElseThrow();
    }

    /** @return стандартные правила; источники перечислены в docs/sources.txt */
    private static List<FileSignature> defaultSignatures() {
        List<FileSignature> rules = new ArrayList<>();
        add(rules, "png", "PNG", List.of(".png"), "89504E470D0A1A0A");
        add(rules, "jpeg", "JPEG", List.of(".jpg", ".jpeg"), "FFD8FF");
        add(rules, "gif", "GIF", List.of(".gif"), "474946383761", "474946383961");
        add(rules, "bmp", "BMP", List.of(".bmp"), "424D");
        add(rules, "pdf", "PDF", List.of(".pdf"), "255044462D");
        add(rules, "zip", "ZIP", List.of(".zip"), "504B0304", "504B0506", "504B0708");
        add(rules, "rar", "RAR", List.of(".rar"), "526172211A0700", "526172211A070100");
        add(rules, "7z", "7Z", List.of(".7z"), "377ABCAF271C");
        add(rules, "gzip", "GZIP", List.of(".gz"), "1F8B");
        return rules;
    }

    /**
     * Добавляет несколько правил одного формата без дублирования его описания.
     * @param rules заполняемый список
     * @param id идентификатор
     * @param name название
     * @param extensions допустимые суффиксы
     * @param hexSignatures сигнатуры в шестнадцатеричной записи
     */
    private static void add(List<FileSignature> rules, String id, String name,
                            List<String> extensions, String... hexSignatures) {
        FileType type = new FileType(id, name, extensions);
        for (String hex : hexSignatures) {
            rules.add(new FileSignature(type, HexFormat.of().parseHex(hex), 0));
        }
    }
}
