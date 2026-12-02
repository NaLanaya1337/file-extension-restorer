package ru.lysov.fileextension;

import java.util.Arrays;
import java.util.Objects;

/** Одно точное правило сопоставления байтов с форматом. */
public final class FileSignature {
    /** Формат, которому принадлежит правило. */
    private final FileType type;
    /** Защитная копия байтов сигнатуры. */
    private final byte[] bytes;
    /** Смещение сигнатуры от начала файла. */
    private final int offset;

    /**
     * Создаёт правило и сохраняет защитную копию байтов.
     * @param type формат
     * @param bytes непустая последовательность
     * @param offset смещение от начала файла
     * @throws IllegalArgumentException если правило некорректно
     */
    public FileSignature(FileType type, byte[] bytes, int offset) {
        if (type == null || bytes == null || bytes.length == 0 || offset < 0
                || (long) offset + bytes.length > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Некорректная сигнатура или смещение");
        }
        this.type = type;
        this.bytes = bytes.clone();
        this.offset = offset;
    }

    /**
     * Сравнивает сигнатуру с частью заголовка; недостаток байтов означает несовпадение.
     * @param data прочитанные байты от начала файла
     * @return true при полном совпадении
     */
    public boolean matches(byte[] data) {
        Objects.requireNonNull(data, "Данные не заданы");
        return data.length >= getRequiredLength()
                && Arrays.equals(bytes, 0, bytes.length, data, offset, getRequiredLength());
    }

    /** @return соответствующий формат */
    public FileType getType() {
        return type;
    }

    /** @return защитная копия сигнатуры */
    public byte[] getBytes() {
        return bytes.clone();
    }

    /** @return смещение от начала файла */
    public int getOffset() {
        return offset;
    }

    /** @return число байтов от начала файла, достаточное для проверки */
    public int getRequiredLength() {
        return offset + bytes.length;
    }
}
