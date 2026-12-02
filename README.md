# Анализ и восстановление расширения файла

Курсовая работа по Java. Лысов А. В., группа ИБ-2515, 2026 год.

Приложение определяет формат по начальным байтам и предлагает исправить расширение. Доступны графический и консольный режимы.

Поддерживаются PNG, JPEG, GIF, BMP, PDF, ZIP, RAR, 7Z и GZIP. DOCX/XLSX/PPTX определяются только как ZIP-контейнеры. Переименование не преобразует содержимое файла. При неизвестном или неоднозначном результате возможен ручной выбор; он не считается автоматическим распознаванием.

## Сборка

Нужен JDK 17 или новее и доступ к Интернету для первой сборки.

Linux/macOS:
```sh
bash gradlew clean test jar consoleJar javadoc
```
Windows:
```bat
gradlew.bat clean test jar consoleJar javadoc
```

Готовые JAR появляются в `build/libs`. Для Linux x64:
```sh
java -jar build/libs/file-extension-restorer-1.1.0-gui-linux.jar
java -jar build/libs/file-extension-restorer-1.1.0-console.jar
```

При сборке на другой ОС платформа JavaFX выбирается автоматически. Проверена графическая сборка для Linux x64; Windows и macOS отдельно не испытывались.

## Где что находится

- `src/main/java/ru/lysov/fileextension` — код приложения.
- `src/main/resources` — оформление окна и настройки Log4j 2.
- `src/test` — тесты основной логики, консоли и графического интерфейса.
- `build.gradle` — настройки сборки и зависимостей.
- `gradle`, `gradlew`, `gradlew.bat` — Gradle Wrapper, позволяющий собрать проект без отдельной установки Gradle.

Основные классы: ConsoleApplication, FileType, FileSignature, SignatureRepository, FileTypeDetector, DetectionResult, DetectionStatus, ExtensionRestorer. GuiApplication отвечает за окно, Launcher — за режим запуска.

## Проверки и документация

`bash gradlew test` запускает тесты основной логики и консоли. `bash gradlew guiTest` требует графического дисплея; тест перетаскивания использует курсор. Нативный диалог выбора файла проверяется вручную.

JavaDoc-комментарии находятся в исходных Java-файлах. После выполнения `bash gradlew javadoc` HTML-документация доступна в `build/docs/javadoc/index.html`. Отчёты тестов: `build/reports/tests/test/index.html` и `build/reports/tests/guiTest/index.html`.

Журнал сохраняется в `logs/application.log` и выводится в консоль. Папки `build`, `logs` и `.gradle` создаются при работе и не включаются в репозиторий.

## Использованные материалы

При реализации интерфейса адаптированы примеры официальной документации OpenJFX:

- [FileChooser](https://openjfx.io/javadoc/21/javafx.graphics/javafx/stage/FileChooser.html) — открытие диалога и проверка отмены выбора.
- [DragEvent](https://openjfx.io/javadoc/21/javafx.graphics/javafx/scene/input/DragEvent.html) — обработка перетаскивания; пример передачи текста адаптирован для одного файла.
- [Task](https://openjfx.io/javadoc/21/javafx.graphics/javafx/concurrent/Task.html) — фоновая операция с обновлением интерфейса через обработчики результата.

Сигнатуры взяты из спецификаций форматов. Подробные ссылки, описание адаптаций и результаты испытаний приведены в отчёте по курсовой работе. Скриншоты и рабочие заметки не входят в этот репозиторий.
