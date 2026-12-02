package ru.lysov.fileextension;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import javax.imageio.ImageIO;
import javafx.application.Platform;
import javafx.geometry.Point2D;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.image.WritableImage;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.StackPane;
import javafx.scene.robot.Robot;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/** Проверка реального окна JavaFX; запускается отдельно задачей guiTest. */
@Tag("gui")
class GuiApplicationTest {
    /** Временные копии файлов, не пользовательские оригиналы. */
    @TempDir Path directory;
    /** Окно текущего сценария. */
    private Stage stage;

    /** Инициализирует JavaFX один раз для набора проверок. */
    @BeforeAll
    static void initializeToolkit() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        Platform.startup(() -> {
            Platform.setImplicitExit(false);
            started.countDown();
        });
        assertTrue(started.await(15, TimeUnit.SECONDS));
    }

    /** Создаёт новое рабочее окно перед каждым сценарием. */
    @BeforeEach
    void openWindow() throws Exception {
        open(new SignatureRepository());
    }

    /** Закрывает окна, включая возможный незавершённый диалог. */
    @AfterEach
    void closeWindows() throws Exception {
        fx(() -> {
            List.copyOf(Window.getWindows()).forEach(Window::hide);
            return null;
        });
    }

    /** Освобождает графическую среду после тестов. */
    @AfterAll
    static void stopToolkit() {
        Platform.exit();
    }

    /** Проверяет исходное окно и создаёт настоящий снимок сцены JavaFX. */
    @Test
    void initialWindowHasThreeWaysToChooseFile() throws Exception {
        assertNotNull(fx(() -> stage.getScene().lookup("#choose-file")));
        assertNotNull(fx(() -> stage.getScene().lookup("#drop-zone")));
        assertNotNull(fx(() -> stage.getScene().lookup("#file-path")));
        snapshot("01-start.png");
    }

    /** Проверяет реальный PNG, отдельное подтверждение и неизменность байтов. */
    @Test
    void restoresRealPngAfterExplicitConfirmation() throws Exception {
        Path file = createPng("Изображение.old");
        byte[] before = Files.readAllBytes(file);
        enter(file);
        awaitStatus("MATCHED");
        snapshot("02-png-found.png");
        Platform.runLater(() -> button("rename").fire());
        await(() -> fxUnchecked(() -> findConfirmation() != null));
        fx(() -> { clickConfirmation("Переименовать"); return null; });
        await(() -> fxUnchecked(() -> feedback().startsWith("Готово:")));
        assertArrayEquals(before, Files.readAllBytes(directory.resolve("Изображение.png")));
        assertFalse(Files.exists(file));
        assertEquals("Другой файл", fx(() -> button("leave-unchanged").getText()));
        snapshot("03-renamed.png");
    }

    /** Проверяет отмену в диалоге без изменения файла. */
    @Test
    void cancellationKeepsOriginalName() throws Exception {
        Path file = createPng("Отмена.old");
        enter(file);
        awaitStatus("MATCHED");
        Platform.runLater(() -> button("rename").fire());
        await(() -> fxUnchecked(() -> findConfirmation() != null));
        fx(() -> { clickConfirmation("Отмена"); return null; });
        assertTrue(Files.exists(file));
        assertFalse(Files.exists(directory.resolve("Отмена.png")));
        assertTrue(fx(() -> feedback().contains("отменено")));
    }

    /** Проверяет отказ от автоматического выбора при UNKNOWN. */
    @Test
    void unknownRequiresManualChoiceAndRetainsStatus() throws Exception {
        Path file = Files.writeString(directory.resolve("Заметка"), "Текст без известной сигнатуры");
        enter(file);
        awaitStatus("UNKNOWN");
        assertTrue(fx(() -> button("rename").isDisabled()));
        fx(() -> { extensions().setValue(".pdf"); return null; });
        assertFalse(fx(() -> button("rename").isDisabled()));
        snapshot("04-unknown-manual.png");
        Platform.runLater(() -> button("rename").fire());
        await(() -> fxUnchecked(() -> findConfirmation() != null));
        fx(() -> { clickConfirmation("Переименовать"); return null; });
        await(() -> Files.exists(directory.resolve("Заметка.pdf")));
        awaitStatus("UNKNOWN");
        assertEquals("Текст без известной сигнатуры", Files.readString(directory.resolve("Заметка.pdf")));
    }

    /** Проверяет AMBIGUOUS на контролируемой базе, а не на выдуманном конфликте форматов. */
    @Test
    void ambiguousListsCandidatesAndHasNoDefaultSelection() throws Exception {
        FileType first = new FileType("a", "Тестовый формат A", List.of(".a"));
        FileType second = new FileType("b", "Тестовый формат B", List.of(".b"));
        closeWindows();
        open(new SignatureRepository(List.of(new FileSignature(first, new byte[]{1}, 0),
                new FileSignature(second, new byte[]{1}, 0))));
        enter(Files.write(directory.resolve("Контролируемый пример"), new byte[]{1}));
        awaitStatus("AMBIGUOUS");
        assertNull(fx(() -> extensions().getValue()));
        assertEquals(".a — кандидат", fx(() -> extensions().getConverter().toString(".a")));
        fx(() -> { extensions().setValue(".b"); return null; });
        snapshot("05-ambiguous-test-database.png");
        assertTrue(fx(() -> status().contains("AMBIGUOUS")));
    }

    /** Проверяет ошибку пути отдельно от неизвестного формата. */
    @Test
    void readFailureDoesNotOfferManualRename() throws Exception {
        enter(directory.resolve("Несуществующий файл"));
        await(() -> fxUnchecked(() -> feedback().startsWith("Ошибка чтения")));
        assertNull(fx(() -> stage.getScene().lookup("#manual-extension")));
        assertNull(fx(() -> stage.getScene().lookup("#rename")));
        snapshot("06-read-error.png");
    }

    /** Проверяет конфликт целевого имени без перезаписи другого файла. */
    @Test
    void existingDestinationIsNotOverwritten() throws Exception {
        Path file = createPng("Конфликт.old");
        Path target = Files.writeString(directory.resolve("Конфликт.png"), "Существующий файл");
        enter(file);
        awaitStatus("MATCHED");
        fx(() -> { button("rename").fire(); return null; });
        assertTrue(fx(() -> feedback().contains("Имя занято")));
        assertTrue(Files.exists(file));
        assertEquals("Существующий файл", Files.readString(target));
        snapshot("07-name-conflict.png");
    }

    /** Проверяет допустимое расширение JPEG и сброс результата при редактировании пути. */
    @Test
    void preservesJpegAliasAndInvalidatesEditedPath() throws Exception {
        Path file = Files.write(directory.resolve("Фото.JPEG"), new byte[]{(byte) 255, (byte) 216, (byte) 255});
        enter(file);
        awaitStatus("MATCHED");
        assertTrue(fx(() -> button("rename").isDisabled()));
        snapshot("08-valid-jpeg-extension.png");
        fx(() -> { pathField().setText("другой путь"); return null; });
        assertNull(fx(() -> stage.getScene().lookup("#rename")));
        assertTrue(Files.exists(file));
    }

    /** Проверяет изменение содержимого после анализа: операция должна быть остановлена. */
    @Test
    void changedSourceMustBeAnalyzedAgain() throws Exception {
        Path file = createPng("Изменённый.old");
        enter(file);
        awaitStatus("MATCHED");
        Files.writeString(file, "другое содержимое");
        Platform.runLater(() -> button("rename").fire());
        await(() -> fxUnchecked(() -> findConfirmation() != null));
        fx(() -> { clickConfirmation("Переименовать"); return null; });
        await(() -> fxUnchecked(() -> feedback().contains("изменился после анализа")));
        assertTrue(Files.exists(file));
        assertFalse(Files.exists(directory.resolve("Изменённый.png")));
    }

    /** Проверяет настоящий жест перетаскивания между двумя окнами JavaFX. */
    @Test
    void acceptsFileByDragAndDrop() throws Exception {
        Path file = createPng("Перетаскивание.old");
        Stage dragSource = fx(() -> {
            Stage window = new Stage();
            Label label = new Label("Тестовый файл");
            label.setOnDragDetected(event -> {
                ClipboardContent content = new ClipboardContent();
                content.putFiles(List.of(file.toFile()));
                label.startDragAndDrop(TransferMode.COPY).setContent(content);
                event.consume();
            });
            window.setScene(new Scene(new StackPane(label), 180, 90));
            window.setX(5);
            window.setY(5);
            window.show();
            return window;
        });
        Point2D from = fx(() -> dragSource.getScene().getRoot().localToScreen(90, 45));
        Point2D to = fx(() -> stage.getScene().lookup("#drop-zone").localToScreen(100, 100));
        Robot robot = fx(Robot::new);
        fx(() -> { robot.mouseMove(from); robot.mousePress(MouseButton.PRIMARY); return null; });
        for (int step = 1; step <= 20; step++) {
            double fraction = step / 20.0;
            fx(() -> { robot.mouseMove(from.interpolate(to, fraction)); return null; });
            Thread.sleep(35);
        }
        fx(() -> { robot.mouseRelease(MouseButton.PRIMARY); return null; });
        awaitStatus("MATCHED");
        assertEquals(file.toString(), fx(() -> pathField().getText()));
        fx(() -> { dragSource.hide(); return null; });
    }

    /** Проверяет выбор настоящего файла через системный диалог GTK. */
    @org.junit.jupiter.api.Disabled("Нативный диалог GTK проверяется вручную: недоступен в изолированной тестовой среде")
    @Test
    void selectsFileThroughSystemChooser() throws Exception {
        Path file = createPng("chosen-file.old");
        Platform.runLater(() -> button("choose-file").fire());
        Thread.sleep(700);
        java.awt.Robot keyboard = new java.awt.Robot();
        java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(
                new java.awt.datatransfer.StringSelection(file.toString()), null);
        keyboard.keyPress(java.awt.event.KeyEvent.VK_CONTROL);
        keyboard.keyPress(java.awt.event.KeyEvent.VK_L);
        keyboard.keyRelease(java.awt.event.KeyEvent.VK_L);
        keyboard.keyRelease(java.awt.event.KeyEvent.VK_CONTROL);
        Thread.sleep(200);
        keyboard.keyPress(java.awt.event.KeyEvent.VK_CONTROL);
        keyboard.keyPress(java.awt.event.KeyEvent.VK_V);
        keyboard.keyRelease(java.awt.event.KeyEvent.VK_V);
        keyboard.keyRelease(java.awt.event.KeyEvent.VK_CONTROL);
        Thread.sleep(200);
        keyboard.keyPress(java.awt.event.KeyEvent.VK_ENTER);
        keyboard.keyRelease(java.awt.event.KeyEvent.VK_ENTER);
        awaitStatus("MATCHED");
        assertEquals(file.toString(), fx(() -> pathField().getText()));
    }

    /** Проверяет читаемость при минимальном разрешённом размере окна. */
    @Test
    void rendersAtMinimumWindowSize() throws Exception {
        fx(() -> { stage.setWidth(820); stage.setHeight(600); return null; });
        enter(createPng("Длинное название проверяемого изображения.old"));
        awaitStatus("MATCHED");
        snapshot("09-small-window.png");
    }

    /**
     * Создаёт рабочее окно с заданной базой.
     * @param repository проверенная база
     */
    private void open(SignatureRepository repository) throws Exception {
        stage = fx(() -> {
            Stage window = new Stage();
            new GuiApplication(repository).start(window);
            window.setX(210);
            window.setY(100);
            return window;
        });
    }

    /**
     * Создаёт полноценный PNG для сценария, а не один заголовок.
     * @param name имя файла
     * @return путь к изображению
     */
    private Path createPng(String name) throws IOException {
        Path path = directory.resolve(name);
        BufferedImage image = new BufferedImage(24, 24, BufferedImage.TYPE_INT_RGB);
        ImageIO.write(image, "png", path.toFile());
        return path;
    }

    /**
     * Запускает анализ через реальное поле ввода и кнопку.
     * @param path путь к проверяемому файлу
     */
    private void enter(Path path) throws Exception {
        fx(() -> {
            pathField().setText(path.toString());
            button("analyze").fire();
            return null;
        });
    }

    /** @return поле пути текущей сцены */
    private TextField pathField() {
        return (TextField) stage.getScene().lookup("#file-path");
    }

    /** @return список ручного выбора текущей сцены */
    @SuppressWarnings("unchecked")
    private ComboBox<String> extensions() {
        return (ComboBox<String>) stage.getScene().lookup("#manual-extension");
    }

    /**
     * Находит кнопку текущей сцены.
     * @param id идентификатор
     * @return кнопка
     */
    private Button button(String id) {
        return (Button) stage.getScene().lookup("#" + id);
    }

    /** @return текст строки состояния */
    private String feedback() {
        return ((Label) stage.getScene().lookup("#feedback")).getText();
    }

    /** @return исходный статус анализа либо пустая строка до завершения чтения */
    private String status() {
        Label label = (Label) stage.getScene().lookup("#analysis-status");
        return label == null ? "" : label.getText();
    }

    /** @return открытый диалог подтверждения либо null */
    private DialogPane findConfirmation() {
        return Window.getWindows().stream().filter(Window::isShowing).map(Window::getScene)
                .filter(Objects -> Objects != null).map(Scene::getRoot)
                .filter(DialogPane.class::isInstance).map(DialogPane.class::cast).findFirst().orElse(null);
    }

    /**
     * Нажимает кнопку реального диалога.
     * @param text текст кнопки
     */
    private void clickConfirmation(String text) {
        DialogPane pane = findConfirmation();
        pane.getButtonTypes().stream().filter(type -> type.getText().equals(text))
                .findFirst().ifPresent(type -> ((Button) pane.lookupButton(type)).fire());
    }

    /**
     * Ожидает результата асинхронного анализа.
     * @param expected ожидаемое значение
     */
    private void awaitStatus(String expected) throws Exception {
        await(() -> fxUnchecked(() -> status().contains(expected)));
    }

    /**
     * Ожидает условие с ограничением времени; не блокирует поток JavaFX.
     * @param condition ожидаемое условие
     */
    private void await(BooleanSupplier condition) throws Exception {
        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (!condition.getAsBoolean() && System.nanoTime() < deadline) {
            Thread.sleep(30);
        }
        assertTrue(condition.getAsBoolean(), "Условие не выполнено за 10 секунд");
    }

    /**
     * Сохраняет пиксели реальной сцены приложения без дорисовки результата.
     * @param filename имя снимка
     */
    private void snapshot(String filename) throws Exception {
        WritableImage image = fx(() -> stage.getScene().snapshot(null));
        int width = (int) image.getWidth();
        int height = (int) image.getHeight();
        BufferedImage output = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                output.setRGB(x, y, image.getPixelReader().getArgb(x, y));
            }
        }
        Path folder = Path.of(System.getProperty("gui.evidence.dir", "build/gui-screenshots"));
        Files.createDirectories(folder);
        ImageIO.write(output, "png", folder.resolve(filename).toFile());
    }

    /**
     * Выполняет обращение к сцене на потоке JavaFX.
     * @param action действие
     * @param <T> тип результата
     * @return результат действия
     */
    private static <T> T fx(Callable<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action);
        Platform.runLater(task);
        return task.get(15, TimeUnit.SECONDS);
    }

    /**
     * Выполняет проверку для ожидающего предиката.
     * @param action действие JavaFX
     * @return логический результат
     */
    private boolean fxUnchecked(Callable<Boolean> action) {
        try {
            return fx(action);
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }
}
