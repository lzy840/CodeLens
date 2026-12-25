package cn.codelens.ui;

import cn.codelens.model.Project;
import cn.codelens.model.Project.*;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.*;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.*;
import javafx.scene.transform.Scale;
import javax.imageio.ImageIO;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** UML 图元使用实际布局坐标，缩放仅施加在整个画布上。 */
public final class Diagram extends BorderPane {
    private static final double WIDTH = 248;
    private static final double GAP = 55;
    private final Map<String, VBox> boxes = new LinkedHashMap<>();
    private final Pane paper = new Pane();
    private final Group lines = new Group();
    private final ScrollPane scroll = new ScrollPane();
    private final Label scaleText = new Label();
    private final CheckBox related = new CheckBox("只看关联类型");
    private final Project project;
    private final BiConsumer<String, Integer> open;
    private final Scale scale = new Scale(1, 1);
    private double zoom = 1;
    private double startX, startY;
    private boolean automatic = true;

    public Diagram(Project project, BiConsumer<String, Integer> open, Consumer<Boolean> export) {
        this.project = project;
        this.open = open;
        paper.getStyleClass().add("paper");
        lines.setMouseTransparent(true);
        paper.getChildren().add(lines);
        for (Type type : project.types()) {
            VBox box = createBox(type);
            boxes.put(type.id(), box);
            paper.getChildren().add(box);
        }
        Group image = new Group(paper);
        image.getTransforms().add(scale);
        StackPane center = new StackPane(new Group(image));
        center.getStyleClass().add("grid");
        scroll.setContent(center);
        scroll.setPannable(true);
        scroll.setFitToWidth(true);
        scroll.setFitToHeight(true);
        scroll.viewportBoundsProperty().addListener((o, before, after) -> {
            if (automatic && after.getWidth() > 0) {
                fit();
            }
        });
        related.setDisable(project.edges().isEmpty());
        related.setTooltip(new Tooltip("显示工程内有继承或实现关系的类型。导出的图片保留当前筛选。"));
        related.setOnAction(e -> arrange());
        HBox tools = new HBox(9, legend(false), new Label("继承"), legend(true), new Label("实现"), related,
                UI.spacer(), UI.button("−", "mini", () -> change(zoom / 1.15)),
                scaleText, UI.button("+", "mini", () -> change(zoom * 1.15)),
                UI.button("适应", "text-btn", this::fit), UI.button("重排", "text-btn", this::arrange),
                UI.button("导出 PNG", "outline", () -> export.accept(false)));
        scaleText.setMinWidth(44);
        scaleText.setAlignment(Pos.CENTER);
        tools.setAlignment(Pos.CENTER_LEFT);
        tools.getStyleClass().add("tools");
        setTop(tools);
        setCenter(scroll);
        if (boxes.isEmpty()) {
            setCenter(new Label("没有可显示的类型，请打开包含 Java 源码的工程或查看检查结果。"));
            tools.setDisable(true);
        }
        arrange();
        Platform.runLater(this::fit);
    }

    private Node legend(boolean dashed) {
        Line shaft = new Line(0, 6, 22, 6);
        shaft.setStroke(Color.web("#69788f"));
        if (dashed) {
            shaft.getStrokeDashArray().setAll(4d, 3d);
        }
        Polygon head = new Polygon(22, 1, 22, 11, 31, 6);
        head.setFill(Color.WHITE);
        head.setStroke(shaft.getStroke());
        return new Group(shaft, head);
    }

    private VBox createBox(Type type) {
        Label badge = UI.label(type.kind().symbol, "kind");
        Label name = UI.label(type.name(), "type-name");
        HBox title = new HBox(9, badge, name, UI.spacer(), UI.label(type.kind().title, "type-label"));
        title.getStyleClass().add("type-head");
        title.setAlignment(Pos.CENTER_LEFT);
        VBox box = new VBox(title);
        box.setMinWidth(WIDTH);
        box.setPrefWidth(WIDTH);
        box.setMaxWidth(WIDTH);
        box.getStyleClass().addAll("class-box", type.kind().name().toLowerCase(Locale.ROOT));
        if (!type.fields().isEmpty()) {
            box.getChildren().add(section(type.fields()));
        }
        if (!type.methods().isEmpty()) {
            box.getChildren().add(section(type.methods()));
        }
        Tooltip.install(title, new Tooltip(type.id() + "\n双击查看源码"));
        box.setOnMousePressed(e -> {
            startX = e.getSceneX() / zoom - box.getLayoutX();
            startY = e.getSceneY() / zoom - box.getLayoutY();
            box.toFront();
            e.consume();
        });
        box.setOnMouseDragged(e -> {
            automatic = false;
            box.relocate(Math.max(10, e.getSceneX() / zoom - startX),
                    Math.max(10, e.getSceneY() / zoom - startY));
            resizePaper();
            connect();
            e.consume();
        });
        box.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2 && e.isStillSincePress()) {
                open.accept(type.file(), type.line());
            }
        });
        return box;
    }

    private VBox section(List<Member> members) {
        VBox section = new VBox(5);
        section.getStyleClass().add("members");
        for (Member member : members) {
            Label row = UI.label(member.signature(), "signature");
            row.setMaxWidth(WIDTH - 34);
            row.setWrapText(true);
            row.setTooltip(new Tooltip(member.signature() + "　·　第 " + member.line() + " 行"));
            section.getChildren().add(row);
        }
        return section;
    }

    public void arrange() {
        paper.applyCss();
        Set<String> connected = new HashSet<>();
        for (Edge edge : project.edges()) {
            connected.add(edge.parent());
            connected.add(edge.child());
        }
        List<String> visible = new ArrayList<>();
        for (String id : boxes.keySet()) {
            VBox box = boxes.get(id);
            boolean active = !related.isSelected() || connected.contains(id);
            box.setManaged(active);
            box.setVisible(active);
            if (active) {
                visible.add(id);
            }
        }
        position(rows(visible));
        resizePaper();
        connect();
        fit();
    }

    /** 从根类型向下分层。循环或非法声明也能在有限轮次内结束。 */
    private List<List<String>> rows(List<String> remaining) {
        Map<String, List<String>> parents = new HashMap<>();
        for (Edge edge : project.edges()) {
            parents.computeIfAbsent(edge.child(), k -> new ArrayList<>()).add(edge.parent());
        }
        Set<String> done = new HashSet<>();
        Map<String, Double> x = new HashMap<>();
        List<List<String>> rows = new ArrayList<>();
        int columns = Math.max(3, (int) Math.ceil(Math.sqrt(remaining.size())));
        while (!remaining.isEmpty()) {
            List<String> level = new ArrayList<>();
            for (String id : remaining) {
                if (done.containsAll(parents.getOrDefault(id, List.of()))) {
                    level.add(id);
                }
            }
            if (level.isEmpty()) {
                level.addAll(remaining);
            }
            sortByParents(level, parents, x);
            for (int i = 0; i < level.size(); i += columns) {
                var row = level.subList(i, Math.min(level.size(), i + columns));
                rows.add(row);
                for (int j = 0; j < row.size(); j++) {
                    x.put(row.get(j), j - row.size() / 2d);
                }
            }
            done.addAll(level);
            remaining.removeAll(level);
        }
        return rows;
    }

    private void sortByParents(List<String> level, Map<String, List<String>> parents, Map<String, Double> x) {
        // 让子类尽可能靠近父类型的中心位置，减少交叉。
        Map<String, Double> centers = new HashMap<>();
        for (String id : level) {
            List<String> group = parents.getOrDefault(id, List.of());
            double sum = 0;
            for (String parent : group) {
                sum += x.getOrDefault(parent, 0d);
            }
            centers.put(id, group.isEmpty() ? 0d : sum / group.size());
        }
        level.sort(Comparator.comparingDouble(centers::get));
    }

    private void position(List<List<String>> rows) {
        int widest = 1;
        for (List<String> row : rows) {
            widest = Math.max(widest, row.size());
        }
        double y = 27;
        for (List<String> row : rows) {
            double height = 0;
            double left = 31 + (widest - row.size()) * (WIDTH + GAP) / 2;
            for (String id : row) {
                VBox box = boxes.get(id);
                box.autosize();
                box.relocate(left, y);
                height = Math.max(height, box.getHeight());
                left += WIDTH + GAP;
            }
            y += height + 82;
        }
    }

    private void resizePaper() {
        double w = 0;
        double h = 0;
        for (VBox box : boxes.values()) {
            if (!box.isVisible()) {
                continue;
            }
            w = Math.max(w, box.getLayoutX() + WIDTH);
            h = Math.max(h, box.getLayoutY() + box.getHeight());
        }
        paper.setPrefSize(w + 31, h + 27);
        paper.resize(w + 31, h + 27);
    }

    private void connect() {
        lines.getChildren().clear();
        for (Edge edge : project.edges()) {
            VBox child = boxes.get(edge.child());
            VBox parent = boxes.get(edge.parent());
            double delta = parent.getLayoutX() - child.getLayoutX();
            double offset = Math.signum(delta) * 28;
            double x = child.getLayoutX() + WIDTH / 2 + offset;
            double y = child.getLayoutY();
            double endX = parent.getLayoutX() + WIDTH / 2 - offset;
            double endY = parent.getLayoutY() + parent.getHeight();
            double mid = (y + endY) / 2;
            Color ink = Color.web(edge.implementation() ? "#138876" : "#68759a");
            Polyline path = new Polyline(x, y, x, mid, endX, mid, endX, endY + 13);
            path.setStroke(ink);
            path.setStrokeWidth(1.7);
            if (edge.implementation()) {
                path.getStrokeDashArray().addAll(6d, 4d);
            }
            Polygon triangle = new Polygon(endX, endY + 1, endX - 7, endY + 13, endX + 7, endY + 13);
            triangle.setFill(Color.WHITE);
            triangle.setStroke(ink);
            triangle.setStrokeWidth(1.65);
            lines.getChildren().addAll(path, triangle);
        }
    }

    private void applyZoom(double value) {
        zoom = Math.min(2.5, Math.max(0.05, value));
        scale.setX(zoom);
        scale.setY(zoom);
        scaleText.setText(Math.round(zoom * 100) + "%");
    }

    private void change(double value) {
        automatic = false;
        applyZoom(value);
    }

    private void fit() {
        automatic = true;
        Bounds b = scroll.getViewportBounds();
        if (b.getWidth() > 0 && b.getHeight() > 0) {
            applyZoom(Math.min(1.2, Math.min((b.getWidth() - 4) / paper.getWidth(),
                    (b.getHeight() - 4) / paper.getHeight())));
        }
    }

    public byte[] png() throws IOException {
        double factor = Math.min(2, 5000 / Math.max(paper.getWidth(), paper.getHeight()));
        SnapshotParameters params = new SnapshotParameters();
        params.setFill(Color.web("#f7f9fd"));
        params.setTransform(new Scale(factor, factor));
        WritableImage snapshot = paper.snapshot(params, null);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(SwingFXUtils.fromFXImage(snapshot, null), "png", bytes);
        return bytes.toByteArray();
    }
}
