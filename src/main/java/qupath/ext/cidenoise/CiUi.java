package qupath.ext.cidenoise;

/* Shared CI control conventions. Project images use QuPath's own selection pane. */
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.stage.Window;
import qupath.lib.gui.QuPathGUI;
import qupath.lib.gui.dialogs.ProjectDialogs;
import qupath.lib.projects.ProjectImageEntry;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

final class CiUi {
    static Button button(String label) {
        var button = new Button(label);
        decorate(button);
        return button;
    }

    static <T> Dialog<T> dialog() {
        var dialog = new Dialog<T>();
        dialog.setDialogPane(new DialogPane() {
            @Override protected Node createButtonBar() {
                var control = super.createButtonBar();
                if (control instanceof ButtonBar bar)
                    bar.setButtonOrder("L_E+U+FBXI_YNCHAO_R");
                return control;
            }
        });
        decorate(dialog.getDialogPane());
        return dialog;
    }

    static void decorate(ButtonBase button) {
        if (button.getGraphic() == null && button.getText() != null && !button.getText().isBlank()) {
            var icon = new Label(symbol(button.getText()));
            icon.setMouseTransparent(true);
            icon.setStyle("-fx-font-weight: bold; -fx-font-size: 12px;");
            button.setGraphic(icon);
            button.setAccessibleText(button.getText());
            button.setGraphicTextGap(6);
        }
    }

    static void decorate(Node node) {
        if (node instanceof ButtonBase button && !(button instanceof CheckBox) && !(button instanceof RadioButton))
            decorate(button);
        if (node instanceof javafx.scene.Parent parent)
            parent.getChildrenUnmodifiable().forEach(CiUi::decorate);
    }

    static void decorate(DialogPane pane) {
        for (var type : pane.getButtonTypes()) {
            var node = pane.lookupButton(type);
            if (node instanceof ButtonBase button) decorate(button);
        }
        pane.getButtonTypes().addListener((javafx.collections.ListChangeListener<ButtonType>) ignored ->
                javafx.application.Platform.runLater(() -> {
                    for (var type : pane.getButtonTypes())
                        if (pane.lookupButton(type) instanceof ButtonBase button) decorate(button);
                }));
        if (pane.getContent() != null) decorate(pane.getContent());
    }

    static Optional<List<ProjectImageEntry<BufferedImage>>> chooseImages(QuPathGUI gui, Window owner,
            List<ProjectImageEntry<BufferedImage>> available, List<ProjectImageEntry<BufferedImage>> selected,
            String title, String hint) {
        var pane = ProjectDialogs.createImageChoicePane(gui, available, selected, hint);
        var dialog = CiUi.<ButtonType>dialog();
        dialog.initOwner(owner);
        dialog.setTitle(title);
        dialog.setResizable(true);
        dialog.getDialogPane().setMinWidth(630);
        dialog.getDialogPane().setContent(pane);
        dialog.getDialogPane().getButtonTypes().setAll(ButtonType.APPLY, ButtonType.CANCEL);
        return dialog.showAndWait().filter(ButtonType.APPLY::equals).map(type -> List.copyOf(pane.getTargetItems()));
    }

    private static String symbol(String label) {
        var text = label.toLowerCase(Locale.ROOT);
        if (text.matches(".*(run|train|apply|predict|execute|start).*")) return "▶";
        if (text.matches(".*(stop|pause).*")) return "■";
        if (text.matches(".*(cancel|close|remove|delete|clear).*")) return "×";
        if (text.matches(".*(new|add|create).*")) return "+";
        if (text.matches(".*(save|export|download).*")) return "↓";
        if (text.matches(".*(choose|select|open|browse|import|load).*")) return "↗";
        if (text.matches(".*(help|documentation).*")) return "?";
        if (text.matches(".*(settings|configure|advanced).*")) return "⚙";
        if (text.matches(".*(mcp|connect).*")) return "↔";
        if (text.matches(".*(refresh|restore|reset|undo|reload).*")) return "↻";
        if (text.matches(".*(copy|duplicate).*")) return "▣";
        if (text.matches(".*(compare|preview|view|show).*")) return "◫";
        if (text.matches(".*(test|validate|check).*")) return "✓";
        if (text.matches(".*(edit|rename).*")) return "✎";
        return "◆";
    }
}
