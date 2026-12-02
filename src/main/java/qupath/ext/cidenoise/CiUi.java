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
    static MenuItem item(String label) { return item(label, iconFor(label)); }

    static MenuItem item(String label, Node graphic) {
        return new MenuItem(label, graphic == null ? iconFor(label) : graphic);
    }

    static Menu menuGroup(String label) {
        var menu = new Menu(label);
        menu.setGraphic(iconFor(label));
        return menu;
    }

    static Button button(String label) {
        var button = new Button(label);
        decorate(button);
        return button;
    }

    static <T> Dialog<T> dialog() {
        var dialog = new Dialog<T>();
        dialog.setDialogPane(new DialogPane() {
            @Override protected Node createButton(ButtonType type) {
                var node = super.createButton(type);
                if (node instanceof ButtonBase button) {
                    decorate(button);
                    ButtonBar.setButtonUniformSize(button, false);
                }
                return node;
            }

            @Override protected Node createButtonBar() {
                var control = super.createButtonBar();
                if (control instanceof ButtonBar bar)
                    bar.setButtonOrder("L_E+U+FBXI_YNCHAO_R");
                return control;
            }
        });
        return dialog;
    }

    static void decorate(ButtonBase button) {
        size(button);
        if (button.getGraphic() == null && button.getText() != null && !button.getText().isBlank()) {
            button.setGraphic(iconFor(button.getText()));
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

    static Node iconFor(String label) {
        var icon = new javafx.scene.canvas.Canvas(18, 18);
        icon.setMouseTransparent(true);
        var g = icon.getGraphicsContext2D();
        g.setFill(javafx.scene.paint.Color.web("#176d64"));
        g.fillRoundRect(0, 0, 18, 18, 6, 6);
        g.setStroke(javafx.scene.paint.Color.web("#cbf5df"));
        g.setFill(javafx.scene.paint.Color.web("#cbf5df"));
        g.setLineWidth(1.35);
        g.setLineCap(javafx.scene.shape.StrokeLineCap.ROUND);
        var text = label.toLowerCase(Locale.ROOT);
        if (text.matches(".*(run|train|apply|predict|execute|start).*") && !text.contains("calibrat")) {
            g.fillPolygon(new double[]{6, 13, 6}, new double[]{4.5, 9, 13.5}, 3);
        } else if (text.matches(".*(stop|pause).*")) {
            if (text.contains("pause")) {
                g.fillRoundRect(5, 4.5, 3, 9, 1, 1);
                g.fillRoundRect(10, 4.5, 3, 9, 1, 1);
            } else g.fillRoundRect(5, 5, 8, 8, 2, 2);
        } else if (text.matches(".*(remove|delete|clear).*")) {
            g.strokeRoundRect(6, 6.5, 6, 7.5, 1, 1);
            g.strokeLine(4.5, 5, 13.5, 5);
            g.strokeLine(7.5, 3.5, 10.5, 3.5);
        } else if (text.matches(".*(cancel|close).*")) {
            g.strokeOval(4, 4, 10, 10);
            g.strokeLine(7, 7, 11, 11);
            g.strokeLine(7, 11, 11, 7);
        } else if (text.matches(".*(calibrat|measure).*")) {
            g.strokeRoundRect(3.5, 6, 11, 6, 1.5, 1.5);
            for (int x = 6; x <= 12; x += 3) g.strokeLine(x, 6, x, x == 9 ? 10 : 8.5);
        } else if (text.matches(".*(settings|configure|advanced|preset).*")) {
            g.strokeLine(4, 6, 14, 6);
            g.strokeLine(4, 12, 14, 12);
            g.fillOval(6, 4, 4, 4);
            g.fillOval(9, 10, 4, 4);
        } else if (text.matches(".*(mcp|connect).*")) {
            g.strokeRoundRect(4, 4, 5, 5, 1.5, 1.5);
            g.strokeRoundRect(9, 9, 5, 5, 1.5, 1.5);
            g.strokeLine(8, 10, 10, 8);
        } else if (text.matches(".*(save|export|download).*")) {
            g.strokeRoundRect(4.5, 4, 9, 10, 2, 2);
            g.strokeLine(7, 4, 7, 7);
            g.strokeLine(7, 7, 11, 7);
            g.strokeRoundRect(7, 10, 4, 4, 1, 1);
        } else if (text.matches(".*(choose|select|open|browse|import|load).*")) {
            g.strokeRoundRect(3.5, 6, 11, 8, 1.5, 1.5);
            g.strokeLine(3.5, 6, 5.5, 4);
            g.strokeLine(5.5, 4, 9, 4);
            g.strokeLine(9, 4, 10, 6);
        } else if (text.matches(".*(help|documentation).*")) {
            g.strokeRoundRect(4.5, 4, 9, 10, 1.5, 1.5);
            g.strokeLine(7, 7, 11, 7);
            g.strokeLine(7, 10, 11, 10);
        } else if (text.matches(".*(refresh|restore|reset|undo|reload).*")) {
            g.strokeArc(4, 4, 10, 10, 45, 285, javafx.scene.shape.ArcType.OPEN);
            g.strokeLine(12.5, 4, 14, 7.5);
            g.strokeLine(14, 7.5, 10.5, 7.5);
        } else if (text.matches(".*(copy|duplicate).*")) {
            g.strokeRoundRect(7, 7, 7, 7, 1.5, 1.5);
            g.strokeLine(4.5, 11, 4.5, 4.5);
            g.strokeLine(4.5, 4.5, 11, 4.5);
        } else if (text.matches(".*(test|validate|check).*")) {
            g.strokeRoundRect(4, 4, 10, 10, 2, 2);
            g.strokeLine(6, 9, 8.2, 11);
            g.strokeLine(8.2, 11, 12, 7);
        } else if (text.matches(".*(compare|preview|view|show|image).*")) {
            g.strokeRoundRect(3.5, 4, 11, 10, 2, 2);
            g.fillOval(10, 6, 2.5, 2.5);
            g.strokeLine(5, 12, 8, 9);
            g.strokeLine(8, 9, 12.5, 13);
        } else {
            g.strokeRoundRect(4.5, 3.5, 9, 11, 1.5, 1.5);
            g.strokeLine(7, 7.5, 11, 7.5);
            g.strokeLine(7, 10.5, 11, 10.5);
        }
        return icon;
    }

    private static void size(ButtonBase button) {
        button.setMinHeight(33);
        button.setPrefHeight(33);
        button.setMaxHeight(33);
    }
}
