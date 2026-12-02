package ru.lysov.fileextension;

import javafx.application.Application;

/** Точка входа JAR, отдельная от Application для обычного запуска java -jar. */
public final class Launcher {
    /** Запрещает создание служебного класса. */
    private Launcher() { }

    /**
     * Открывает графическое окно либо консольный режим по явному аргументу.
     * @param args --console для прежнего консольного интерфейса
     */
    public static void main(String[] args) {
        if (args.length > 0 && "--console".equals(args[0])) {
            ConsoleApplication.main(args);
        } else {
            Application.launch(GuiApplication.class, args);
        }
    }
}
