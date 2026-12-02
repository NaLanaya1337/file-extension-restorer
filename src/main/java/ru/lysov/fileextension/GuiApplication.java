package ru.lysov.fileextension;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javafx.application.Application;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.util.StringConverter;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Графический сценарий поверх тех же классов анализа и переименования, что и консоль. */
public final class GuiApplication extends Application {
    /** Журнал анализа, выбора пользователя и файловых операций. */
    private static final Logger LOGGER = LogManager.getLogger(GuiApplication.class);
    /** База форматов, проверяемая до показа рабочего окна. */
    private SignatureRepository repository;
    /** Общий с консолью анализатор. */
    private FileTypeDetector detector;
    /** Общая с консолью реализация переименования. */
    private final ExtensionRestorer restorer = new ExtensionRestorer();
    /** Признак фоновой файловой операции. */
    private final BooleanProperty busy = new SimpleBooleanProperty();
    /** Главная сцена, владелец диалогов. */
    private Stage stage;
    /** Поле ручного ввода пути. */
    private final TextField pathField = new TextField();
    /** Область выбора и перетаскивания файла. */
    private VBox inputPanel;
    /** Область результата с заменяемым содержимым. */
    private final VBox resultPanel = new VBox(16);
    /** Сообщение о текущей операции или ошибке. */
    private final Label feedback = new Label();
    /** Последний успешно проанализированный файл. */
    private Path source;
    /** Неизменяемый исходный результат анализа. */
    private DetectionResult result;
    /** Атрибуты источника для обнаружения его изменения перед переименованием. */
    private BasicFileAttributes analyzedAttributes;
    /** Кнопка применения выбранного расширения. */
    private Button renameButton;
    /** Подпись предварительного просмотра нового имени. */
    private Label targetPreview;
    /** Выбранное расширение; null до ручного выбора. */
    private String selectedExtension;
    /** Признак программного обновления поля пути. */
    private boolean updatingPath;

    /** Создаёт интерфейс; JavaFX вызывает конструктор автоматически. */
    public GuiApplication() { }

    /**
     * Создаёт окно и подключает оформление.
     * @param primaryStage главное окно JavaFX
     */
    @Override
    public void start(Stage primaryStage) {
        stage = primaryStage;
        try {
            repository = repository == null ? new SignatureRepository() : repository;
            detector = new FileTypeDetector(repository);
            ScrollPane frame = new ScrollPane(buildWindow());
            frame.setFitToWidth(true);
            frame.setFitToHeight(true);
            frame.getStyleClass().add("app-scroll");
            Scene scene = new Scene(frame, 980, 680);
            scene.getStylesheets().add(Objects.requireNonNull(
                    getClass().getResource("/application.css")).toExternalForm());
            stage.setScene(scene);
            stage.setTitle("Анализ файла");
            stage.setMinWidth(820);
            stage.setMinHeight(560);
            stage.setOnCloseRequest(event -> {
                if (busy.get()) {
                    event.consume();
                    showFeedback("Дождитесь завершения файловой операции.", false);
                }
            });
            stage.show();
            LOGGER.info("Графическое приложение запущено");
        } catch (RuntimeException exception) {
            LOGGER.error("Не удалось запустить интерфейс", exception);
            new Alert(Alert.AlertType.ERROR, "Не удалось запустить приложение: "
                    + exception.getMessage(), ButtonType.CLOSE).showAndWait();
        }
    }

    /**
     * Создаёт окно с контролируемой базой для графических тестов.
     * @param repository проверенная тестовая база
     */
    GuiApplication(SignatureRepository repository) {
        this.repository = repository;
    }

    /** @return содержимое окна с двумя рабочими колонками и строкой состояния */
    private VBox buildWindow() {
        VBox root = new VBox(26);
        root.getStyleClass().add("app-root");
        root.setPadding(new Insets(30, 36, 24, 36));
        root.setMinHeight(Region.USE_PREF_SIZE);
        inputPanel = buildInputPanel();
        resultPanel.getStyleClass().add("result-panel");
        resultPanel.setPadding(new Insets(26));
        resultPanel.setMinWidth(0);
        resultPanel.setPrefWidth(390);
        ScrollPane results = new ScrollPane(resultPanel);
        results.setFitToWidth(true);
        results.getStyleClass().add("result-scroll");
        results.setMinWidth(0);
        HBox columns = new HBox(24, inputPanel, results);
        HBox.setHgrow(inputPanel, Priority.ALWAYS);
        HBox.setHgrow(results, Priority.ALWAYS);
        VBox.setVgrow(columns, Priority.ALWAYS);
        columns.setMinHeight(Region.USE_PREF_SIZE);
        resetResult();
        feedback.setId("feedback");
        feedback.setWrapText(true);
        feedback.getStyleClass().add("feedback");
        feedback.setMinHeight(36);
        ProgressIndicator progress = new ProgressIndicator();
        progress.setMaxSize(20, 20);
        progress.visibleProperty().bind(busy);
        progress.managedProperty().bind(busy);
        HBox status = new HBox(12, progress, feedback);
        status.setAlignment(Pos.CENTER_LEFT);
        root.getChildren().addAll(buildHeader(), columns, status, buildFooter());
        installDrop(root);
        return root;
    }

    /** @return заголовок приложения и краткое объяснение задачи */
    private VBox buildHeader() {
        return new VBox(8, label("Анализ файла", "page-title"));
    }

    /** @return выбор через проводник, область перетаскивания и ввод пути */
    private VBox buildInputPanel() {
        VBox panel = new VBox(18);
        panel.setPrefWidth(460);
        panel.setMinWidth(0);
        Label step = label("ФАЙЛ", "section-label");
        Button choose = new Button("Выбрать файл");
        choose.setId("choose-file");
        choose.getStyleClass().add("primary-button");
        choose.setOnAction(event -> chooseFile());
        VBox drop = new VBox(15, fileIcon(), label("Перетащите файл", "drop-title"), choose);
        drop.setId("drop-zone");
        drop.getStyleClass().add("drop-zone");
        drop.setAlignment(Pos.CENTER);
        drop.setPadding(new Insets(30, 15, 30, 15));
        drop.setMinHeight(245);
        pathField.setId("file-path");
        pathField.setPromptText("Путь к файлу");
        pathField.setOnAction(event -> analyzeEnteredPath());
        pathField.textProperty().addListener((observable, oldValue, newValue) -> {
            if (!updatingPath) {
                resetResult();
                showFeedback("", false);
            }
        });
        Button analyze = new Button("Проверить");
        analyze.setId("analyze");
        analyze.getStyleClass().add("secondary-button");
        analyze.setOnAction(event -> analyzeEnteredPath());
        HBox pathRow = new HBox(10, pathField, analyze);
        HBox.setHgrow(pathField, Priority.ALWAYS);
        Label formats = label("PNG · JPEG · GIF · BMP · PDF\nZIP · RAR · 7Z · GZIP", "formats");
        formats.setWrapText(true);
        panel.getChildren().addAll(step, drop, label("Путь к файлу", "field-label"), pathRow, formats);
        panel.disableProperty().bind(busy);
        return panel;
    }

    /** @return собственная контурная пиктограмма файла, без внешних изображений */
    private StackPane fileIcon() {
        SVGPath icon = new SVGPath();
        icon.setContent("M 4 1 L 28 1 L 42 15 L 42 53 L 4 53 Z M 28 1 L 28 15 L 42 15 "
                + "M 13 29 L 33 29 M 13 37 L 28 37");
        icon.getStyleClass().add("file-icon");
        StackPane background = new StackPane(icon);
        background.getStyleClass().add("icon-background");
        background.setMaxSize(84, 84);
        background.setMinSize(84, 84);
        return background;
    }

    /** @return постоянное пояснение о границах операции */
    private Label buildFooter() {
        Label footer = label("Содержимое файла не изменяется.", "footer");
        footer.setWrapText(true);
        return footer;
    }

    /**
     * Создаёт подпись с классом оформления.
     * @param text текст
     * @param style имя CSS-класса
     * @return подпись
     */
    private Label label(String text, String style) {
        Label label = new Label(text);
        label.getStyleClass().add(style);
        return label;
    }

    /** Открывает стандартный диалог выбора без фильтра по расширению. */
    private void chooseFile() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Выберите файл для анализа");
        try {
            File selected = chooser.showOpenDialog(stage);
            if (selected != null) {
                analyze(selected.toPath());
            }
        } catch (RuntimeException exception) {
            reportError("Не удалось открыть выбор файла", exception);
        }
    }

    /** Разбирает введённый путь; кавычки вокруг пути допускаются. */
    private void analyzeEnteredPath() {
        try {
            String value = pathField.getText().strip();
            if (value.startsWith("\"") && value.endsWith("\"") && value.length() >= 2) {
                value = value.substring(1, value.length() - 1);
            }
            if (value.isBlank()) {
                throw new IllegalArgumentException("Сначала выберите файл или введите его путь.");
            }
            analyze(Path.of(value));
        } catch (IllegalArgumentException | SecurityException exception) {
            reportError("Не удалось прочитать путь", exception);
        }
    }

    /**
     * Подключает приём одного файла; перенос не перемещает исходник.
     * @param target область приёма
     */
    private void installDrop(Node target) {
        target.setOnDragOver(event -> {
            if (!busy.get() && event.getDragboard().hasFiles()) {
                event.acceptTransferModes(TransferMode.COPY);
                if (!inputPanel.lookup("#drop-zone").getStyleClass().contains("drop-active")) {
                    inputPanel.lookup("#drop-zone").getStyleClass().add("drop-active");
                }
            }
            event.consume();
        });
        target.setOnDragExited(event -> clearDropHighlight());
        target.setOnDragDropped(event -> {
            boolean accepted = !busy.get() && event.getDragboard().hasFiles();
            if (accepted) {
                List<File> files = event.getDragboard().getFiles();
                if (files.size() == 1) {
                    analyze(files.get(0).toPath());
                } else {
                    accepted = false;
                    showFeedback("Перетащите один файл: приложение анализирует файлы по очереди.", true);
                }
            }
            clearDropHighlight();
            event.setDropCompleted(accepted);
            event.consume();
        });
    }

    /** Снимает визуальную подсветку области перетаскивания. */
    private void clearDropHighlight() {
        inputPanel.lookup("#drop-zone").getStyleClass().removeAll("drop-active");
    }

    /**
     * Читает файл в фоне, чтобы медленный диск не блокировал окно.
     * @param path выбранный путь
     */
    private void analyze(Path path) {
        if (busy.get()) {
            return;
        }
        resetResult();
        Path requested = path.toAbsolutePath().normalize();
        setDisplayedPath(requested);
        showFeedback("Проверяем содержимое файла…", false);
        runInBackground(() -> {
            BasicFileAttributes before = readAttributes(requested);
            DetectionResult detected = detector.detect(requested);
            BasicFileAttributes after = readAttributes(requested);
            ensureUnchanged(before, after);
            analyzedAttributes = after;
            return detected;
        }, detected -> {
            source = requested;
            result = detected;
            showResult();
            LOGGER.info("file={} status={} candidates={}", source, result.getStatus(),
                    result.getCandidates().stream().map(FileType::getId).toList());
            showFeedback("", false);
        }, "Ошибка чтения файла");
    }

    /**
     * Обновляет поле пути без сброса уже показанного результата.
     * @param path отображаемый путь
     */
    private void setDisplayedPath(Path path) {
        updatingPath = true;
        pathField.setText(path.toString());
        updatingPath = false;
    }

    /** Убирает прошлый результат при выборе или вводе другого файла. */
    private void resetResult() {
        source = null;
        result = null;
        analyzedAttributes = null;
        selectedExtension = null;
        renameButton = null;
        Label empty = label("Файл не выбран", "result-title");
        resultPanel.getChildren().setAll(label("РЕЗУЛЬТАТ", "section-label"), empty);
    }

    /** Показывает статус и действия; ручной выбор не меняет результат анализа. */
    private void showResult() {
        resultPanel.getChildren().setAll(label("РЕЗУЛЬТАТ", "section-label"));
        Label badge = label(statusText(), result.isUnique() ? "badge-success" : "badge-warning");
        badge.setId("analysis-status");
        badge.setWrapText(true);
        Label filename = label(source.getFileName().toString(), "result-title");
        filename.setWrapText(true);
        filename.setId("source-name");
        resultPanel.getChildren().addAll(badge, filename);
        if (analyzedAttributes.size() == 0) {
            addExplanation("Файл пуст.", "notice");
        }
        if (result.isUnique()) {
            showMatchedResult();
        } else {
            showManualResult();
        }
        if (result.getCandidates().stream().anyMatch(type -> type.getId().equals("zip"))) {
            addExplanation("ZIP-контейнер. DOCX / XLSX / PPTX отдельно не определяются.", "notice");
        }
        addRenameControls();
        updateTargetPreview();
    }

    /** @return понятная подпись и точное имя исходного статуса */
    private String statusText() {
        return switch (result.getStatus()) {
            case MATCHED -> "MATCHED";
            case UNKNOWN -> "UNKNOWN · Неизвестный формат";
            case AMBIGUOUS -> "AMBIGUOUS · Несколько форматов";
        };
    }

    /** Предлагает расширение найденного формата, сохраняя допустимый текущий вариант. */
    private void showMatchedResult() {
        FileType type = result.getCandidates().get(0);
        String current = restorer.getExtension(source);
        selectedExtension = type.acceptsExtension(current) ? current : type.getPreferredExtension();
        addExplanation("Формат: " + type.getName() + "\nРасширение: " + selectedExtension, "type-description");
    }

    /** Предлагает ручной список без заранее выбранного расширения. */
    private void showManualResult() {
        if (!result.getCandidates().isEmpty()) {
            addExplanation("Кандидаты: " + String.join(", ", result.getCandidates().stream()
                    .map(FileType::getName).toList()), "type-description");
        }
        addExplanation("Ручной выбор не определяет тип и не изменяет содержимое.", "notice");
        ComboBox<String> extensions = new ComboBox<>();
        extensions.setId("manual-extension");
        extensions.setPromptText("Выбрать расширение");
        extensions.setMaxWidth(Double.MAX_VALUE);
        extensions.getItems().setAll(repository.getTypes().stream()
                .flatMap(type -> type.getExtensions().stream()).distinct().toList());
        extensions.setConverter(extensionConverter());
        extensions.valueProperty().addListener((observable, oldValue, newValue) -> {
            selectedExtension = newValue;
            updateTargetPreview();
        });
        resultPanel.getChildren().add(extensions);
    }

    /** @return отображение расширений с отметками кандидатов */
    private StringConverter<String> extensionConverter() {
        return new StringConverter<>() {
            /** @return текст расширения с отметкой кандидата */
            @Override
            public String toString(String extension) {
                if (extension == null) {
                    return "";
                }
                boolean candidate = result != null && result.getCandidates().stream()
                        .anyMatch(type -> type.acceptsExtension(extension));
                return extension + (candidate ? " — кандидат" : "");
            }

            /** @return исходная строка; редактирование ComboBox отключено */
            @Override
            public String fromString(String text) {
                return text;
            }
        };
    }

    /**
     * Добавляет переносимое пояснение в карточку результата.
     * @param text текст
     * @param style класс оформления
     */
    private void addExplanation(String text, String style) {
        Label explanation = label(text, style);
        explanation.setWrapText(true);
        explanation.setMinHeight(Region.USE_PREF_SIZE);
        resultPanel.getChildren().add(explanation);
    }

    /** Добавляет предварительное имя и две явные альтернативы пользователя. */
    private void addRenameControls() {
        targetPreview = label("", "target-name");
        targetPreview.setId("target-name");
        targetPreview.setWrapText(true);
        renameButton = new Button("Переименовать…");
        renameButton.setId("rename");
        renameButton.getStyleClass().add("primary-button");
        renameButton.setOnAction(event -> confirmRename());
        Button leave = new Button("Оставить как есть");
        leave.setId("leave-unchanged");
        leave.getStyleClass().add("text-button");
        leave.setOnAction(event -> {
            LOGGER.info("status={} operation=CANCELLED file={}", result.getStatus(), source);
            showFeedback("Без изменений.", false);
            resetResult();
        });
        resultPanel.getChildren().addAll(label("НОВОЕ ИМЯ", "section-label"),
                targetPreview, renameButton, leave);
        resultPanel.disableProperty().bind(busy);
    }

    /** Обновляет предварительное имя; без ручного выбора изменение недоступно. */
    private void updateTargetPreview() {
        if (renameButton == null) {
            return;
        }
        if (selectedExtension == null) {
            targetPreview.setText("—");
            renameButton.setDisable(true);
            return;
        }
        Path target = restorer.buildTargetPath(source, selectedExtension);
        targetPreview.setText(target.getFileName().toString());
        boolean unchanged = source.equals(target);
        renameButton.setDisable(unchanged);
        renameButton.setText(unchanged ? "Расширение уже подходит" : "Переименовать…");
    }

    /** Показывает оба имени и запрашивает отдельное подтверждение операции. */
    private void confirmRename() {
        if (busy.get() || result == null || selectedExtension == null) {
            return;
        }
        Path target = restorer.buildTargetPath(source, selectedExtension);
        LOGGER.info("status={} extension={} mode={}", result.getStatus(), selectedExtension,
                result.isUnique() ? "AUTOMATIC" : "MANUAL");
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            reportError("Имя занято. Другой файл не будет заменён", new FileAlreadyExistsException(target.toString()));
            return;
        }
        ButtonType accept = new ButtonType("Переименовать", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = new ButtonType("Отмена", ButtonBar.ButtonData.CANCEL_CLOSE);
        Alert dialog = new Alert(Alert.AlertType.CONFIRMATION, "", accept, cancel);
        dialog.initOwner(stage);
        dialog.setTitle("Подтвердите новое имя");
        dialog.setHeaderText("Изменить расширение этого файла?");
        dialog.setContentText("Сейчас:\n" + source + "\n\nПосле изменения:\n" + target
                + "\n\nСодержимое файла останется прежним.");
        dialog.getDialogPane().setMinWidth(560);
        dialog.getDialogPane().getStylesheets().add(stage.getScene().getStylesheets().get(0));
        if (dialog.showAndWait().orElse(cancel) == accept) {
            rename(target);
        } else {
            LOGGER.info("operation=CANCELLED file={}", source);
            showFeedback("Переименование отменено. Файл не изменён.", false);
        }
    }

    /**
     * Выполняет подтверждённое переименование в фоне.
     * @param target подтверждённый целевой путь
     */
    private void rename(Path target) {
        Path original = source;
        BasicFileAttributes expected = analyzedAttributes;
        DetectionStatus status = result.getStatus();
        showFeedback("Переименовываем файл…", false);
        runInBackground(() -> {
            ensureUnchanged(expected, readAttributes(original));
            return restorer.restore(original, target);
        }, renamed -> {
            LOGGER.info("status={} operation=RENAMED source={} target={}", status, original, renamed);
            setDisplayedPath(renamed);
            source = renamed;
            ((Label) resultPanel.lookup("#source-name")).setText(renamed.getFileName().toString());
            targetPreview.setText(renamed.getFileName().toString());
            renameButton.setDisable(true);
            renameButton.setText("Переименовано");
            Button next = (Button) resultPanel.lookup("#leave-unchanged");
            next.setText("Другой файл");
            next.setOnAction(event -> chooseFile());
            Node manualChoice = resultPanel.lookup("#manual-extension");
            if (manualChoice != null) {
                manualChoice.setDisable(true);
            }
            showFeedback("Готово: " + renamed.getFileName(), false);
        }, "Не удалось переименовать файл");
    }

    /**
     * Читает атрибуты без следования по ссылке.
     * @param path путь
     * @return атрибуты файла
     * @throws IOException при ошибке доступа
     */
    private BasicFileAttributes readAttributes(Path path) throws IOException {
        return Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
    }

    /**
     * Обнаруживает обычные изменения источника между анализом и подтверждением.
     * @param before сохранённые атрибуты
     * @param after текущие атрибуты
     * @throws IOException если источник изменился; это не атомарная блокировка файла
     */
    private void ensureUnchanged(BasicFileAttributes before, BasicFileAttributes after) throws IOException {
        if (before.size() != after.size() || !before.lastModifiedTime().equals(after.lastModifiedTime())
                || !Objects.equals(before.fileKey(), after.fileKey())) {
            throw new IOException("Файл изменился после анализа. Проверьте его заново.");
        }
    }

    /**
     * Запускает файловую задачу и возвращает обновления интерфейса в поток JavaFX.
     * @param operation файловая операция
     * @param onSuccess действие при успехе
     * @param errorTitle краткое сообщение об ошибке
     * @param <T> тип результата
     */
    private <T> void runInBackground(Callable<T> operation, Consumer<T> onSuccess, String errorTitle) {
        busy.set(true);
        Task<T> task = new Task<>() {
            /** @return результат файловой операции */
            @Override
            protected T call() throws Exception {
                return operation.call();
            }
        };
        task.setOnSucceeded(event -> {
            busy.set(false);
            onSuccess.accept(task.getValue());
        });
        task.setOnFailed(event -> {
            busy.set(false);
            reportError(errorTitle, task.getException());
            if (renameButton != null) {
                renameButton.setDisable(true);
            }
        });
        Thread worker = new Thread(task, "file-operation");
        worker.setDaemon(true);
        worker.start();
    }

    /**
     * Показывает обработанную ошибку без подмены результата статусом UNKNOWN.
     * @param title контекст ошибки
     * @param exception причина
     */
    private void reportError(String title, Throwable exception) {
        LOGGER.error("operation=FAILED {}", title, exception);
        String detail = exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage();
        showFeedback(title + ": " + detail, true);
    }

    /**
     * Показывает короткое сообщение в нижней строке.
     * @param message текст
     * @param error true для ошибки
     */
    private void showFeedback(String message, boolean error) {
        feedback.setText(message);
        feedback.getStyleClass().remove("feedback-error");
        if (error) {
            feedback.getStyleClass().add("feedback-error");
        }
    }
}
