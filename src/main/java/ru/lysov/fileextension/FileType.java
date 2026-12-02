package ru.lysov.fileextension;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Неизменяемое описание формата и его допустимых расширений. */
public final class FileType {
    /** Устойчивый идентификатор формата. */
    private final String id;
    /** Отображаемое название формата. */
    private final String name;
    /** Допустимые расширения в порядке предпочтения. */
    private final List<String> extensions;

    /**
     * Создаёт формат; первое расширение является рекомендуемым.
     * @param id устойчивый идентификатор
     * @param name отображаемое название
     * @param extensions расширения с точкой
     * @throws IllegalArgumentException если описание некорректно
     */
    public FileType(String id, String name, List<String> extensions) {
        if (id == null || !id.matches("[a-z0-9]+") || name == null || name.isBlank()) {
            throw new IllegalArgumentException("Некорректный идентификатор или название формата");
        }
        if (extensions == null || extensions.isEmpty()) {
            throw new IllegalArgumentException("У формата должны быть расширения");
        }
        extensions.forEach(FileType::validateExtension);
        this.id = id;
        this.name = name;
        this.extensions = extensions.stream().map(value -> value.toLowerCase(Locale.ROOT)).toList();
        if (this.extensions.stream().distinct().count() != this.extensions.size()) {
            throw new IllegalArgumentException("Повторяющиеся расширения формата");
        }
    }

    /**
     * Проверяет безопасную запись суффикса.
     * @param extension расширение с точкой
     * @throws IllegalArgumentException если расширение содержит недопустимые символы
     */
    static void validateExtension(String extension) {
        if (extension == null || !extension.matches("\\.[a-zA-Z0-9]+")) {
            throw new IllegalArgumentException("Недопустимое расширение");
        }
    }

    /** @return устойчивый идентификатор формата */
    public String getId() {
        return id;
    }

    /** @return название формата */
    public String getName() {
        return name;
    }

    /** @return неизменяемый список допустимых расширений */
    public List<String> getExtensions() {
        return extensions;
    }

    /** @return рекомендуемое расширение */
    public String getPreferredExtension() {
        return extensions.get(0);
    }

    /**
     * Проверяет допустимость расширения без учёта регистра.
     * @param extension проверяемое расширение
     * @return true для допустимого расширения
     */
    public boolean acceptsExtension(String extension) {
        return extensions.stream().anyMatch(value -> value.equalsIgnoreCase(extension));
    }

    /**
     * Сравнивает форматы по устойчивому идентификатору.
     * @param other сравниваемый объект
     * @return true при одинаковом идентификаторе
     */
    @Override
    public boolean equals(Object other) {
        return other instanceof FileType type && id.equals(type.id);
    }

    /** @return хеш идентификатора */
    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
