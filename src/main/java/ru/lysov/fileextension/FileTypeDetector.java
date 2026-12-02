package ru.lysov.fileextension;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Objects;

/** Читает необходимый заголовок и сопоставляет его с проверенной базой. */
public final class FileTypeDetector {
    /** Проверенная база сигнатур. */
    private final SignatureRepository repository;

    /**
     * Создаёт анализатор.
     * @param repository проверенная база правил
     */
    public FileTypeDetector(SignatureRepository repository) {
        this.repository = Objects.requireNonNull(repository);
    }

    /**
     * Анализирует обычный файл без перехода по символической ссылке.
     * @param path путь к файлу
     * @return результат анализа, включая UNKNOWN для пустого файла
     * @throws IOException при ошибке доступа или чтения; это не UNKNOWN
     */
    public DetectionResult detect(Path path) throws IOException {
        ExtensionRestorer.validateSource(path);
        byte[] data;
        try (InputStream input = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
            data = input.readNBytes(repository.getRequiredLength());
        }
        return new DetectionResult(repository.getSignatures().stream()
                .filter(signature -> signature.matches(data))
                .map(FileSignature::getType).distinct().toList());
    }
}
