package cn.codelens;

import cn.codelens.ui.Workspace;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;
import java.nio.file.Path;

public final class Main extends Application {
    @Override
    public void start(Stage stage) {
        Workspace workspace = new Workspace(stage, Path.of(System.getProperty("user.home"), ".codelens", "history.db"));
        Scene scene = new Scene(workspace, 1280, 840);
        stage.setTitle("CodeLens   ·   Java 源码与答辩练习");
        stage.setMinWidth(1000);
        stage.setMinHeight(680);
        stage.setScene(scene);
        stage.show();
        var args = getParameters().getRaw();
        workspace.load(args.isEmpty() ? Path.of("examples", "BookRoom") : Path.of(args.get(0)));
    }

    public static void main(String[] args) {
        launch(args);
    }
}
