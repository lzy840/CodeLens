package cn.codelens.ui;

import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

final class UI {
    private UI() { }

    static Label label(String text, String style) {
        Label node = new Label(text);
        node.getStyleClass().add(style);
        return node;
    }

    static Button button(String text, String style, Runnable action) {
        Button node = new Button(text);
        node.getStyleClass().add(style);
        node.setOnAction(e -> action.run());
        return node;
    }

    static Region spacer() {
        Region region = new Region();
        HBox.setHgrow(region, Priority.ALWAYS);
        VBox.setVgrow(region, Priority.ALWAYS);
        return region;
    }
}
