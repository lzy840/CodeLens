package cn.codelens;

import cn.codelens.model.Project;
import cn.codelens.service.Analyzer;
import cn.codelens.service.Report;
import cn.codelens.ui.Diagram;
import cn.codelens.ui.Workspace;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.Stage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** 直接渲染真实的 JavaFX 场景，不打开桌面窗口。 */
public final class UiTest extends Application {
    private final Path out = Path.of("out/preview");
    private Workspace workspace;
    private Scene scene;
    private static Throwable failure;

    @Override
    public void start(Stage stage) throws Exception {
        Files.createDirectories(out);
        workspace = new Workspace(stage, out.resolve("recent.db"));
        scene = new Scene(workspace, 1280, 840);
        stage.setScene(scene);
        Project sample = new Analyzer(40).scan(Path.of("examples/BookRoom"));
        workspace.display(sample);
        snapshot("before");
        Platform.runLater(() -> {
            try {
                TabPane tabs = (TabPane) workspace.lookup(".workspace-tabs");
                Diagram diagram = (Diagram) tabs.getTabs().get(0).getContent();
                snapshot("overview");
                if (diagram.lookupAll(".class-box").size() != 5) {
                    throw new AssertionError("Wrong type count");
                }
                byte[] png = diagram.png();
                Files.write(out.resolve("BookRoom.png"), png);
                Report.write(sample, png, out.resolve("BookRoom.html"));
                tabs.getSelectionModel().select(1);
                snapshot("checks");
                Button button = (Button) workspace.lookupAll(".button").stream()
                        .filter(n -> n instanceof Button b && b.getText().startsWith("查看源码") && b.isVisible())
                        .findFirst().orElseThrow();
                button.fire();
                if (tabs.getSelectionModel().getSelectedIndex() != 2) {
                    throw new AssertionError("Source jump failed");
                }
                snapshot("source");
                tabs.getSelectionModel().select(3);
                snapshot("statistics");
                tabs.getSelectionModel().select(4);
                snapshot("practice");
                Button reveal = (Button) workspace.lookup("#reveal");
                if (workspace.lookup(".explanation").isVisible()) {
                    throw new AssertionError("Unexpected answer");
                }
                reveal.fire();
                snapshot("answer");
                if (!workspace.lookup(".explanation").isVisible()) {
                    throw new AssertionError("Answer hidden");
                }
                press("下一题");
                snapshot("second");
                if (workspace.lookup(".explanation").isVisible()) {
                    throw new AssertionError("Next answer should be hidden");
                }
                press("定位到源码");
                if (tabs.getSelectionModel().getSelectedIndex() != 2
                        || ((ListView<?>) workspace.lookup(".source")).getSelectionModel().getSelectedIndex() != 3) {
                    throw new AssertionError("Wrong location for Book");
                }
                var self = new Analyzer(40).scan(Path.of("src/main/java"));
                if (self.issues().stream().anyMatch(i -> i.error())) {
                    throw new AssertionError(self.issues());
                }
                workspace.display(self);
                snapshot("layout");
                ((Diagram) tabs.getTabs().get(0).getContent()).arrange();
                snapshot("self");
                Diagram ownDiagram = (Diagram) tabs.getTabs().get(0).getContent();
                ((CheckBox) ownDiagram.lookup(".check-box")).fire();
                snapshot("focus");
                if (ownDiagram.lookupAll(".class-box").stream().filter(n -> n.isVisible()).count() != 3) {
                    throw new AssertionError("Expected CheckRule and its two implementations");
                }
                Report.write(self, ownDiagram.png(), out.resolve("CodeLens.html"));
                System.out.printf("Self scan: %d files; %d types; %d methods; %d links; %d notices%n",
                        self.files().size(), self.types().size(), self.methods(), self.edges().size(), self.issues().size());
                System.out.println("JavaFX smoke tests passed");
            } catch (Throwable ex) {
                failure = ex;
            } finally {
                Platform.exit();
            }
        });
    }

    private void press(String label) {
        for (var node : workspace.lookupAll(".button")) {
            if (node instanceof Button button && button.getText().startsWith(label)) {
                button.fire();
                return;
            }
        }
        throw new AssertionError(label);
    }

    private void snapshot(String name) throws Exception {
        workspace.applyCss();
        workspace.layout();
        ImageIO.write(SwingFXUtils.fromFXImage(scene.snapshot(null), null), "png",
                out.resolve(name + ".png").toFile());
    }

    public static void main(String[] args) {
        launch(args);
        if (failure != null) {
            throw new AssertionError(failure);
        }
    }
}
