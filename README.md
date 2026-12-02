# Анализ и восстановление расширения файла

Курсовая работа по Java. Лысов А. В., группа ИБ-2515, 2026 год.

Приложение определяет формат файла по начальным байтам и позволяет восстановить отсутствующее или исправить неправильное расширение. Предусмотрены графический и консольный интерфейсы.

## Возможности

- Определение PNG, JPEG, GIF, BMP, PDF, ZIP, RAR, 7Z и GZIP.
- Выбор файла через системный диалог, перетаскивание или ввод пути.
- Сохранение допустимого расширения, например `.jpg` и `.jpeg` для JPEG.
- Ручной выбор расширения при неизвестном или неоднозначном результате.
- Переименование без перезаписи существующего файла.
- Запись событий в консоль и файл `logs/application.log`.

Переименование изменяет только имя файла. Содержимое остаётся прежним.

## Скачать

Готовые JAR-файлы и HTML-документация доступны в [релизе 1.1.0](https://github.com/NaLanaya1337/file-extension-restorer/releases/tag/v1.1.0).

| Файл | Назначение |
|---|---|
| `file-extension-restorer-1.1.0-gui-linux.jar` | Графическая версия для Linux x64 |
| `file-extension-restorer-1.1.0-gui-win.jar` | Графическая версия для Windows x64 |
| `file-extension-restorer-1.1.0-gui-mac.jar` | Графическая версия для macOS Intel |
| `file-extension-restorer-1.1.0-gui-mac-aarch64.jar` | Графическая версия для macOS Apple Silicon |
| `file-extension-restorer-1.1.0-console.jar` | Консольная версия без JavaFX |
| `file-extension-restorer-1.1.0-javadoc.zip` | HTML-документация |

## Запуск

Требуется Java 17 или новее. Архитектура Java должна соответствовать выбранной графической сборке: x64 или ARM64.

Откройте терминал в папке со скачанным файлом.

**Linux x64**

`java -jar file-extension-restorer-1.1.0-gui-linux.jar`

**Windows x64**

`java -jar file-extension-restorer-1.1.0-gui-win.jar`

**macOS Intel**

`java -jar file-extension-restorer-1.1.0-gui-mac.jar`

**macOS Apple Silicon**

`java -jar file-extension-restorer-1.1.0-gui-mac-aarch64.jar`

**Консольная версия**

`java -jar file-extension-restorer-1.1.0-console.jar`

Для просмотра скачанной документации распакуйте архив JavaDoc и откройте `javadoc/index.html`.

## Сборка из исходников

Для сборки требуется JDK 17. Gradle Wrapper включён в репозиторий; отдельно устанавливать Gradle не нужно. При первой сборке необходим интернет для загрузки Gradle и зависимостей.

Скачайте и распакуйте исходники либо клонируйте репозиторий. Откройте терминал в каталоге, содержащем `build.gradle`.

**Linux и macOS**

`bash gradlew clean test jar consoleJar javadoc`

**Windows PowerShell**

`.\gradlew.bat clean test jar consoleJar javadoc`

Результаты:

- `build/libs/` — готовые JAR-файлы;
- `build/docs/javadoc/index.html` — документация;
- `build/reports/tests/test/index.html` — отчёт основных тестов.

По умолчанию платформа графического JAR определяется по ОС и архитектуре Java, используемой для запуска Gradle.

Для сборки под другую платформу предусмотрен параметр `javafxPlatform`:

- Windows x64: `bash gradlew jar -PjavafxPlatform=win`
- macOS Intel: `bash gradlew jar -PjavafxPlatform=mac`
- macOS Apple Silicon: `bash gradlew jar -PjavafxPlatform=mac-aarch64`
- Linux x64: `bash gradlew jar -PjavafxPlatform=linux`

В Windows вместо `bash gradlew` используется `.\gradlew.bat`.

## Тестирование

Основные тесты запускаются командой:

`bash gradlew test`

Тесты графического интерфейса запускаются отдельно и требуют доступного графического окружения:

`bash gradlew guiTest`

В выполненном наборе испытаний прошли 41 проверка основной логики и консоли и 11 графических проверок. Один автоматический сценарий системного диалога выбора файла отключён; его результат не включён в число успешных тестов.

Запуск готовых JAR проверен на Linux x64. Для графических сборок Windows и macOS проверены сборка, целостность архивов и состав платформенных библиотек; запуск на этих системах пока не проверен.

## Структура проекта

- `src/main/java/ru/lysov/fileextension/` — исходный код приложения.
- `src/main/resources/` — оформление интерфейса и настройка Log4j.
- `src/test/java/ru/lysov/fileextension/` — тесты.
- `gradle/wrapper/`, `gradlew`, `gradlew.bat` — Gradle Wrapper.
- `build.gradle` — зависимости и задачи сборки.
- `settings.gradle` — имя проекта.

Основная логика разделена между классами `FileType`, `FileSignature`, `SignatureRepository`, `FileTypeDetector`, `DetectionResult`, `DetectionStatus` и `ExtensionRestorer`.

`ConsoleApplication` реализует консольный интерфейс, `GuiApplication` — графический, `Launcher` — запуск приложения.

## Использованные технологии

- Java 17 — язык и стандартная библиотека.
- JavaFX — графический интерфейс.
- Log4j 2 — журналирование в консоль и файл.
- Gradle — сборка и управление зависимостями.
- JUnit 5 — автоматические тесты.
- JavaDoc — генерация HTML-документации.
- Stream API — поиск подходящих форматов и исключение повторов.

## Ограничения

- Проверяются сигнатуры из ограниченной базы, а не полная структура файла. Совпадение не подтверждает целостность или безопасность содержимого.
- TXT автоматически не распознаётся.
- DOCX, XLSX и PPTX определяются только как ZIP-контейнеры.
- Несколько подходящих сигнатур одного формата не создают неоднозначность.
- Ручной выбор расширения не считается автоматическим определением типа и не преобразует содержимое.
- Ошибка чтения обрабатывается отдельно от результата `UNKNOWN`.
- Обрабатываются обычные файлы; каталоги и символические ссылки отклоняются.

## Документация и происхождение решений

При реализации использованы спецификации файловых форматов и официальная документация библиотек. Полный список источников и пояснения приведены в отчёте по курсовой работе.

В графическом интерфейсе адаптированы примеры OpenJFX:

- [FileChooser](https://openjfx.io/javadoc/21/javafx.graphics/javafx/stage/FileChooser.html) — открытие диалога и проверка отмены выбора.
- [DragEvent](https://openjfx.io/javadoc/21/javafx.graphics/javafx/scene/input/DragEvent.html) — обработка перетаскивания; передача текста заменена получением файла.
- [Task](https://openjfx.io/javadoc/21/javafx.graphics/javafx/concurrent/Task.html) — выполнение операции в фоновом потоке с отдельной обработкой результата и ошибки.
