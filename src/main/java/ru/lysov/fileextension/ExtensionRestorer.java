package ru.lysov.fileextension;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;

/** Формирует имя и переименовывает файл без изменения содержимого. */
public final class ExtensionRestorer {
    /** Создаёт сервис переименования без собственного состояния. */
    public ExtensionRestorer() { }

    /**
     * Заменяет последний суффикс, кроме точки в начале имени.
     * @param source исходный путь
     * @param extension выбранное расширение с точкой
     * @return путь в том же каталоге
     */
    public Path buildTargetPath(Path source, String extension) {
        FileType.validateExtension(extension);
        String filename = source.getFileName().toString();
        int dot = filename.lastIndexOf('.');
        String base = dot > 0 ? filename.substring(0, dot) : filename;
        return source.resolveSibling(base + extension);
    }

    /**
     * Возвращает текущий суффикс по тому же правилу, что и построение имени.
     * @param source путь
     * @return расширение с точкой либо пустая строка
     */
    public String getExtension(Path source) {
        String filename = source.getFileName().toString();
        int dot = filename.lastIndexOf('.');
        return dot > 0 ? filename.substring(dot) : "";
    }

    /**
     * Повторно проверяет источник и выполняет Files.move без REPLACE_EXISTING.
     * @param source исходный путь
     * @param target подтверждённый целевой путь
     * @return итоговый путь
     * @throws IOException при недоступном источнике, конфликте или ошибке перемещения
     * @throws IllegalArgumentException если пути находятся в разных каталогах
     */
    public Path restore(Path source, Path target) throws IOException {
        Path original = source.toAbsolutePath().normalize();
        Path destination = target.toAbsolutePath().normalize();
        validateSource(original);
        if (!original.getParent().equals(destination.getParent())) {
            throw new IllegalArgumentException("Переименование разрешено только в исходном каталоге");
        }
        if (original.equals(destination)) {
            return original;
        }
        return Files.move(original, destination);
    }

    /**
     * Общая проверка источника перед чтением и переименованием.
     * @param source путь к обычному читаемому файлу
     * @throws IOException если источник не подходит или недоступен
     */
    static void validateSource(Path source) throws IOException {
        BasicFileAttributes attributes = Files.readAttributes(source,
                BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        if (!attributes.isRegularFile() || !Files.isReadable(source)) {
            throw new IOException("Требуется обычный читаемый файл; каталоги и ссылки не поддерживаются");
        }
    }
}
