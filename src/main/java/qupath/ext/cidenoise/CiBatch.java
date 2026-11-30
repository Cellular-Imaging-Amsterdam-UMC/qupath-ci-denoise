package qupath.ext.cidenoise;

import com.google.gson.JsonObject;
import javafx.concurrent.Task;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import qupath.lib.gui.QuPathGUI;
import qupath.lib.gui.dialogs.Dialogs;
import qupath.lib.images.ImageData;
import qupath.lib.projects.Project;
import qupath.lib.projects.ProjectImageEntry;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.*;

final class CiBatch {
    interface Configurator {
        JsonObject configure(QuPathGUI gui, ImageData<BufferedImage> sample, JsonObject previous) throws Exception;
    }
    interface Processor {
        List<ProjectImageEntry<BufferedImage>> run(QuPathGUI gui, Project<BufferedImage> project,
                List<ProjectImageEntry<BufferedImage>> entries, JsonObject settings, Path folder,
                BooleanSupplier cancelled, BiConsumer<Double, String> progress) throws Exception;
    }

    static MenuItem action(QuPathGUI gui, String title, Configurator configure, Processor process) {
        var item = new MenuItem("Run on Project Images…", new Label("▤"));
        item.disableProperty().bind(gui.projectProperty().isNull());
        var running = new AtomicBoolean();
        item.setOnAction(event -> {
            if (running.get()) return;
            var project = gui.getProject();
            if (project == null) return;
            var data = gui.getImageData();
            var current = data == null ? null : project.getEntry(data);
            try {
                var selected = CiUi.chooseImages(gui, gui.getStage(), project.getImageList(),
                        current == null ? List.of() : List.of(current), title + " · Project images",
                        "Move the images to process to the right-hand list.").orElse(List.of());
                if (selected.isEmpty() || gui.getProject() != project) return;
                if (current != null && data.isChanged() && selected.contains(current))
                    throw new IllegalStateException("Save the active image before processing project images.");
                var sample = selected.getFirst().readImageData();
                JsonObject settings;
                try (var server = sample.getServer()) { settings = configure.configure(gui, sample, new JsonObject()); }
                if (settings == null || gui.getProject() != project) return;
                running.set(true);
                execute(gui, title, project, selected, settings, process, running);
            } catch (Exception error) { Dialogs.showErrorMessage(title, error.getMessage()); }
        });
        return item;
    }

    private static void execute(QuPathGUI gui, String title, Project<BufferedImage> project,
            List<ProjectImageEntry<BufferedImage>> entries, JsonObject settings, Processor process, AtomicBoolean running) {
        var cancelled = new AtomicBoolean();
        var task = new Task<Integer>() {
            @Override protected Integer call() throws Exception {
                var projectDir = project.getPath().getParent().toRealPath();
                var base = projectDir.resolve("ci-batch");
                if (!Files.exists(base, LinkOption.NOFOLLOW_LINKS)) Files.createDirectory(base);
                if (!Files.isDirectory(base, LinkOption.NOFOLLOW_LINKS))
                    throw new java.io.IOException("ci-batch must be a regular project directory.");
                var folder = Files.createTempDirectory(base, "run-");
                return process.run(gui, project, entries, settings, folder, cancelled::get, (fraction, detail) -> {
                    updateProgress(fraction, 1);
                    updateMessage(detail);
                }).size();
            }
        };
        var dialog = CiUi.<ButtonType>dialog();
        dialog.setTitle(title);
        dialog.initOwner(gui.getStage());
        dialog.initModality(javafx.stage.Modality.NONE);
        var label = new Label();
        label.textProperty().bind(task.messageProperty());
        label.setWrapText(true);
        var bar = new ProgressBar();
        bar.setMaxWidth(Double.MAX_VALUE);
        bar.progressProperty().bind(task.progressProperty());
        var contents = new VBox(8, label, bar);
        contents.setPrefWidth(500);
        dialog.getDialogPane().setContent(contents);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CANCEL);
        dialog.setOnCloseRequest(event -> {
            if (running.get()) { cancelled.set(true); event.consume(); }
        });
        var listener = (javafx.beans.InvalidationListener) ignored -> cancelled.set(true);
        gui.projectProperty().addListener(listener);
        Runnable finish = () -> {
            gui.projectProperty().removeListener(listener);
            running.set(false);
            dialog.close();
        };
        task.setOnSucceeded(e -> {
            finish.run();
            Dialogs.showInfoNotification(title, "Finished processing " + task.getValue() + " image(s).");
        });
        task.setOnFailed(e -> {
            finish.run();
            if (!(task.getException() instanceof CancellationException) && !cancelled.get())
                Dialogs.showErrorMessage(title, task.getException().getMessage());
        });
        dialog.show();
        Thread.ofVirtual().name("ci-project-batch").start(task);
    }

    private CiBatch() {}
}
