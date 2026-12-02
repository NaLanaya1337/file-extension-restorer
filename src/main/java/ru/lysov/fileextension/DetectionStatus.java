package ru.lysov.fileextension;

/** Возможные результаты успешного чтения и анализа файла. */
public enum DetectionStatus {
    /** Найден один различный формат. */
    MATCHED,
    /** Известные сигнатуры не найдены. */
    UNKNOWN,
    /** Найдены несколько различных форматов. */
    AMBIGUOUS
}
