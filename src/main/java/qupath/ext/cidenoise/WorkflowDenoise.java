package qupath.ext.cidenoise;

import com.google.gson.*;
import qupath.lib.gui.QuPathGUI;
import qupath.lib.images.ImageData;
import qupath.lib.projects.Project;
import qupath.lib.projects.ProjectImageEntry;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;

public final class WorkflowDenoise {
    public static void validateRunSettings(JsonObject config) {
        var options = readOptions(config);
        if (options.strength() == 0) return;
        var problem = CIDenoise.modelProblem(options.model(), options.device(),
                options.fluoResFM() == null ? null : options.fluoResFM().directory());
        if (problem != null) throw new IllegalArgumentException(problem);
    }

    private static CIDenoise.Options readOptions(JsonObject config) {
        return config.isEmpty() ? CIDenoise.Options.defaults() : new Gson().fromJson(config, Settings.class).options();
    }
    private record Settings(String format, boolean maxZ, int tileSize, int overlap, List<Integer> channels,
                            String device, String python, String model, int strength, String weights, String context) {
        static Settings from(CIDenoise.Options o) {
            return new Settings(o.format().name(), o.maxZ(), o.tileSize(), o.overlap(), o.channels(), o.device().name(),
                    o.pythonExecutable() == null ? "" : o.pythonExecutable().toString(), o.model().name(), o.strength(),
                    o.fluoResFM() == null ? "" : o.fluoResFM().directory().toString(),
                    o.fluoResFM() == null ? "" : o.fluoResFM().imageContext());
        }
        CIDenoise.Options options() {
            return new CIDenoise.Options(CIDenoise.Format.OME_ZARR, maxZ, tileSize, overlap, channels,
                    CIDenoise.Device.valueOf(device), python == null || python.isBlank() ? null : Path.of(python),
                    CIDenoise.Model.valueOf(model), strength, weights == null || weights.isBlank() ? null :
                    new CIDenoise.FluoResFMSettings(Path.of(weights), context == null ? "" : context));
        }
    }

    public static JsonObject configure(QuPathGUI gui, ImageData<BufferedImage> image, JsonObject old) {
        return configure(gui, gui.getStage(), image, old);
    }

    public static JsonObject configure(QuPathGUI gui, javafx.stage.Window owner,
                                       ImageData<BufferedImage> image, JsonObject old) {
        var project = gui.getProject();
        var dialog = new CIDenoiseDialog(gui, image, project.getPath().getParent());
        dialog.forWorkflow(old.isEmpty() ? null : new Gson().fromJson(old, Settings.class).options());
        return dialog.show(owner).map(request -> new Gson().toJsonTree(Settings.from(request.options())).getAsJsonObject())
                .orElse(null);
    }

    public static List<ProjectImageEntry<BufferedImage>> run(QuPathGUI gui, Project<BufferedImage> project,
              List<ProjectImageEntry<BufferedImage>> images, JsonObject configuration, Path folder,
              BooleanSupplier cancelled, BiConsumer<Double, String> progress) throws Exception {
        validateRunSettings(configuration);
        var o = readOptions(configuration);
        var results = new ArrayList<ProjectImageEntry<BufferedImage>>();
        for (int i = 0; i < images.size(); i++) {
            if (cancelled.getAsBoolean()) throw new java.util.concurrent.CancellationException();
            var entry = images.get(i);
            var data = entry.readImageData();
            final int index = i;
            try (var server = data.getServer()) {
                progress.accept((double)i / images.size(), entry.getImageName());
                var output = CIDenoise.run(server, List.of(CIDenoise.Region.fullImage(server)), folder, o, cancelled,
                        (done, total, message) -> progress.accept((index + (total == 0 ? 0.0 : (double)done/total)) /
                                images.size(), entry.getImageName() + " · " + message));
                var task = new FutureTask<>(() -> {
                    if (cancelled.getAsBoolean() || gui != null && gui.getProject() != project)
                        throw new java.util.concurrent.CancellationException();
                    var added = CIDenoiseExtension.addToProject(project, output, data.getImageType());
                    if (gui != null) gui.refreshProject();
                    return added;
                });
                if (gui == null) task.run(); else javafx.application.Platform.runLater(task);
                results.add(task.get());
            }
            progress.accept((double)(i + 1) / images.size(), entry.getImageName() + " · Saved");
        }
        return List.copyOf(results);
    }

    private WorkflowDenoise() {}
}
