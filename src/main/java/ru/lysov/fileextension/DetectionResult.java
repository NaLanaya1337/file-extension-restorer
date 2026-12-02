package ru.lysov.fileextension;

import java.util.List;

/** Неизменяемый результат анализа; ручной выбор пользователя здесь не хранится. */
public final class DetectionResult {
    /** Статус исходного анализа. */
    private final DetectionStatus status;
    /** Различные форматы, найденные по сигнатурам. */
    private final List<FileType> candidates;

    /**
     * Удаляет повторения форматов и определяет статус по числу кандидатов.
     * @param candidates найденные форматы
     */
    public DetectionResult(List<FileType> candidates) {
        this.candidates = List.copyOf(candidates).stream().distinct().toList();
        this.status = this.candidates.isEmpty() ? DetectionStatus.UNKNOWN
                : this.candidates.size() == 1 ? DetectionStatus.MATCHED : DetectionStatus.AMBIGUOUS;
    }

    /** @return статус исходного анализа */
    public DetectionStatus getStatus() {
        return status;
    }

    /** @return неизменяемый список различных форматов */
    public List<FileType> getCandidates() {
        return candidates;
    }

    /** @return true, если найден ровно один формат */
    public boolean isUnique() {
        return status == DetectionStatus.MATCHED;
    }
}
