package cn.codelens.ui;

import cn.codelens.dao.HistoryDao;
import cn.codelens.model.Project;
import cn.codelens.model.Project.*;
import cn.codelens.service.Analyzer;
import cn.codelens.service.Report;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.shape.SVGPath;
import javafx.stage.*;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import static cn.codelens.ui.UI.*;

/** 工作台负责导航、文件选择和后台任务。被分析工程的代码只作为文本读取。 */
public final class Workspace extends BorderPane {
    private final Stage stage;
    private final HistoryDao history;
    private final Label status = label("准备就绪", "muted");
    private final MenuButton recent = new MenuButton("最近工程");
    private final Button showReport = button("导出报告", "outline", () -> export(true));
    private final Button refresh = button("重新分析", "text-btn", this::refreshProject);
    private final Button choose = button("＋  打开工程", "primary", this::chooseRoot);
    private final TreeView<String> explorer = new TreeView<>();
    private final TextField filter = new TextField();
    private final TabPane tabs = new TabPane();
    private final Tab codeTab = new Tab("源码浏览");
    private final Tab checks = new Tab("规范检查");
    private final Tab umlTab = new Tab("UML 类图");
    private final Tab practiceTab = new Tab("答辩练习");
    private final Tab statsTab = new Tab("数据统计");
    private final ListView<String> source = new ListView<>();
    private final Label filepath = label("", "mono");
    private final Map<String, Source> files = new LinkedHashMap<>();
    private final Map<TreeItem<String>, String> leaves = new HashMap<>();
    private Project project;
    private Diagram diagram;
    private int limit = 40;

    public Workspace(Stage stage, Path db) {
        this.stage = stage;
        history = new HistoryDao(db);
        getStylesheets().add(Objects.requireNonNull(getClass().getResource("/styles.css")).toExternalForm());
        setTop(header());
        setBottom(bar());
        setLeft(sidebar());
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getTabs().setAll(umlTab, checks, codeTab, statsTab, practiceTab);
        tabs.getSelectionModel().selectedItemProperty().addListener((o, previous, selected) -> {
            if (selected != codeTab) {
                explorer.getSelectionModel().clearSelection();
            }
        });
        tabs.getStyleClass().add("workspace-tabs");
        source.getStyleClass().add("source");
        source.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(String line, boolean empty) {
                super.updateItem(line, empty);
                setText(empty ? null : String.format("%5d   │  %s", getIndex() + 1, line.replace("\t", "    ")));
            }
        });
        HBox fileBar = new HBox(filepath);
        fileBar.getStyleClass().add("tools");
        codeTab.setContent(new BorderPane(source, fileBar, null, null, null));
        showReport.setDisable(true);
        refresh.setDisable(true);
    }

    private Node header() {
        SVGPath glyph = new SVGPath();
        glyph.setContent("M9 3 L2 10 L9 17 M19 3 L26 10 L19 17 M16 0 L12 20");
        glyph.setStyle("-fx-fill:transparent;-fx-stroke:white;-fx-stroke-width:2.6;-fx-stroke-line-cap:round;");
        StackPane logo = new StackPane(glyph);
        logo.getStyleClass().add("logo");
        recent.setOnShowing(e -> recentItems());
        recentItems();
        HBox top = new HBox(12, logo, label("CodeLens", "brand"), label(" / ", "divider"),
                label("Java 源码与答辩练习", "subhead"), spacer(), recent, showReport, choose);
        top.setAlignment(Pos.CENTER_LEFT);
        top.getStyleClass().add("header");
        return top;
    }

    private Node bar() {
        HBox footer = new HBox(9, label("●", "status-dot"), status, spacer(),
                label("Java 17     /     UTF-8     /     本地只读分析", "muted"));
        footer.getStyleClass().add("footer");
        footer.setAlignment(Pos.CENTER_LEFT);
        return footer;
    }

    private void recentItems() {
        recent.getItems().clear();
        try {
            for (var entry : history.recent()) {
                MenuItem item = new MenuItem(entry.path() + "   ·   " + entry.types() + " 个类型 / "
                        + entry.issues() + " 项提示   ·   " + entry.time());
                item.setOnAction(e -> load(entry.path()));
                recent.getItems().add(item);
            }
        } catch (Exception ex) {
            status.setText("历史记录不可用：" + ex.getMessage());
        }
        if (recent.getItems().isEmpty()) {
            MenuItem empty = new MenuItem("还没有分析记录");
            empty.setDisable(true);
            recent.getItems().add(empty);
        }
    }

    private void chooseRoot() {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("选择包含 .java 文件的工程目录");
        File dir = chooser.showDialog(stage);
        if (dir != null) {
            load(dir.toPath());
        }
    }

    private void refreshProject() {
        load(project.root());
    }

    public void load(Path dir) {
        int threshold = limit;
        boolean keepChecks = project != null && project.root().equals(dir.toAbsolutePath().normalize())
                && tabs.getSelectionModel().getSelectedItem() == checks;
        Task<Project> scan = new Task<>() {
            @Override
            protected Project call() throws IOException {
                return new Analyzer(threshold).scan(dir);
            }
        };
        setDisable(true);
        status.setText("正在扫描 " + dir);
        scan.setOnSucceeded(e -> {
            setDisable(false);
            display(scan.getValue());
            if (keepChecks) {
                tabs.getSelectionModel().select(checks);
            }
        });
        scan.setOnFailed(e -> {
            setDisable(false);
            notifyUser("无法读取工程", scan.getException().getMessage());
        });
        Thread thread = new Thread(scan, "project-analysis");
        thread.setDaemon(true);
        thread.start();
    }

    private VBox sidebar() {
        explorer.setShowRoot(true);
        explorer.getSelectionModel().selectedItemProperty().addListener((o, prev, item) -> {
            String file = leaves.get(item);
            if (file != null) {
                openSource(file, 1);
            }
        });
        explorer.setCellFactory(tree -> new TreeCell<>() {
            @Override
            protected void updateItem(String name, boolean empty) {
                super.updateItem(name, empty);
                setText(empty ? null : name);
                setGraphic(null);
                if (!empty) {
                    SVGPath icon = new SVGPath();
                    boolean file = leaves.containsKey(getTreeItem());
                    icon.setContent(file ? "M2 0 H10 L14 4 V16 H2 Z M9 1 V5 H13 M5 8 H11 M5 11 H10"
                            : "M0 3 Q0 2 2 2 H6 L8 4 H15 Q16 4 16 6 V14 H0 Z");
                    icon.setStyle("-fx-stroke:" + (file ? "#737dac" : "#a58643") + ";-fx-fill:"
                            + (file ? "#eef1ff" : "#ffe7aa") + ";-fx-stroke-line-join:round;");
                    setGraphic(icon);
                }
            }
        });
        VBox.setVgrow(explorer, Priority.ALWAYS);
        filter.setPromptText("搜索 Java 文件");
        filter.textProperty().addListener((o, a, b) -> rebuildTree());
        Button sample = button("打开示例工程", "outline", () -> load(Path.of("examples/BookRoom")));
        sample.setMaxWidth(Double.MAX_VALUE);
        Label hints = label("点击文件浏览源码\n双击类图卡片定位声明\n拖动卡片可调整布局", "help");
        VBox box = new VBox(14, label("工程文件", "section-title"), filter, explorer,
                new Separator(), label("操作提示", "section-title"), hints, sample);
        box.getStyleClass().add("sidebar");
        return box;
    }

    private void rebuildTree() {
        if (project == null) {
            return;
        }
        leaves.clear();
        TreeItem<String> root = new TreeItem<>(project.name());
        root.setExpanded(true);
        Map<String, TreeItem<String>> dirs = new HashMap<>();
        for (String name : files.keySet()) {
            if (!name.toLowerCase(Locale.ROOT).contains(filter.getText().trim().toLowerCase(Locale.ROOT))) {
                continue;
            }
            TreeItem<String> parent = root;
            String path = "";
            for (String part : name.split("/")) {
                path += "/" + part;
                TreeItem<String> node = dirs.get(path);
                if (node == null) {
                    node = new TreeItem<>(part);
                    node.setExpanded(true);
                    parent.getChildren().add(node);
                    dirs.put(path, node);
                }
                parent = node;
            }
            leaves.put(parent, name);
        }
        explorer.setRoot(leaves.isEmpty() ? new TreeItem<>("没有匹配的文件") : root);
    }

    /** 刷新整个工作台。测试程序也使用此入口展示同一份分析快照。 */
    public void display(Project result) {
        project = result;
        limit = result.maxLines();
        files.clear();
        for (Source file : project.files()) {
            files.put(file.path(), file);
        }
        filter.clear();
        rebuildTree();
        diagram = new Diagram(project, this::openSource, this::export);
        checks.setText("规范检查  " + result.issues().size());
        checks.setContent(checksView());
        umlTab.setContent(diagram);
        statsTab.setContent(new Statistics(project));
        practiceTab.setContent(new PracticeView(project, files, this::openSource));
        String first = files.isEmpty() ? "" : files.keySet().iterator().next();
        updateSource(first, 1);
        tabs.getSelectionModel().select(result.types().isEmpty() ? 1 : 0);
        setCenter(projectBody(result));
        showReport.setDisable(false);
        refresh.setDisable(false);
        status.setText(files.isEmpty() ? "未读取到 Java 文件，可重新选择工程" :
                "分析完成　·　" + project.lines() + " 行源码　·　" + project.edges().size() + " 条关系");
        try {
            history.save(result);
            recentItems();
        } catch (Exception e) {
            status.setText("分析已完成，历史记录保存失败：" + e.getMessage());
        }
        // 等控件加载 CSS 后再测量卡片，第一次打开时也能准确连接边界。
        applyCss();
        layout();
        diagram.arrange();
    }

    private VBox projectBody(Project result) {
        Label title = label(result.name(), "project-name");
        title.setTooltip(new Tooltip(result.root().toString()));
        boolean sample = result.root().equals(Path.of("examples/BookRoom").toAbsolutePath().normalize());
        Label badge = label(sample ? "示例工程" : "本地工程", "pill");
        HBox titleRow = new HBox(12, title, badge, spacer(), refresh);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        HBox metrics = new HBox(14,
                metric("Java 文件", files.size(), "J", "blue"),
                metric("声明类型", project.types().size(), "C", "purple"),
                metric("声明方法", project.methods(), "ƒ", "green"),
                metric("检查提示", project.issues().size(), "!", "orange"));
        VBox body = new VBox(16, titleRow, metrics, tabs);
        body.getStyleClass().add("body");
        VBox.setVgrow(tabs, Priority.ALWAYS);
        return body;
    }

    private HBox metric(String text, int n, String symbol, String color) {
        Label icon = label(symbol, "metric-icon");
        icon.getStyleClass().add(color);
        Label value = label(String.valueOf(n), "number");
        HBox card = new HBox(12, icon, new VBox(0, label(text, "muted"), value));
        card.getStyleClass().add("metric");
        HBox.setHgrow(card, Priority.ALWAYS);
        card.setPrefWidth(1);
        card.setAlignment(Pos.CENTER_LEFT);
        return card;
    }

    private Node checksView() {
        Spinner<Integer> threshold = new Spinner<>(1, 999, project.maxLines());
        threshold.setPrefWidth(93);
        HBox settings = new HBox(9, label("方法行数上限", "muted"), threshold,
                button("应用并复查", "outline", () -> {
                limit = threshold.getValue();
                refreshProject();
                }), spacer(), label("英文命名约定   ·   含注释与空行", "muted"));
        settings.getStyleClass().add("tools");
        settings.setAlignment(Pos.CENTER_LEFT);
        ListView<Issue> list = new ListView<>();
        list.setPlaceholder(new Label(files.isEmpty() ? "请选择包含 Java 文件的目录" : "已检查的规则均通过"));
        list.getItems().addAll(project.issues());
        list.setCellFactory(v -> new ListCell<>() {
            @Override
            protected void updateItem(Issue item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(null);
                if (!empty) {
                    Label tag = label(item.rule(), item.error() ? "error-tag" : "warn-tag");
                    Label message = label(item.message(), "issue-text");
                    message.setWrapText(true);
                    message.setMaxWidth(530);
                    Label location = label(item.file() + "  ·  第 " + item.line() + " 行", "muted");
                    Button jump = button("查看源码  ›", "text-btn", () -> openSource(item.file(), item.line()));
                    jump.setDisable(!files.containsKey(item.file()));
                    HBox row = new HBox(18, tag, new VBox(6, message, location), spacer(), jump);
                    row.setAlignment(Pos.CENTER_LEFT);
                    row.getStyleClass().add("issue");
                    row.prefWidthProperty().bind(v.widthProperty().subtract(30));
                    setGraphic(row);
                }
            }
        });
        return new BorderPane(list, settings, null, null, null);
    }

    private void updateSource(String file, int line) {
        filepath.setText(file.isEmpty() ? "暂无源码" : file + "   ·   第 " + line + " 行");
        source.getItems().clear();
        if (files.containsKey(file)) {
            source.getItems().setAll(files.get(file).lines());
            source.getSelectionModel().select(line - 1);
            Platform.runLater(() -> source.scrollTo(Math.max(0, line - 5)));
        }
    }

    private void openSource(String file, int line) {
        tabs.getSelectionModel().select(codeTab);
        updateSource(file, line);
    }

    private void export(boolean report) {
        FileChooser chooser = new FileChooser();
        String ext = report ? "html" : "png";
        chooser.setInitialFileName(project.name() + "-CodeLens." + ext);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CodeLens " + ext, "*." + ext));
        File file = chooser.showSaveDialog(stage);
        if (file == null) {
            return;
        }
        try {
            byte[] png = project.types().isEmpty() ? null : diagram.png();
            if (report) {
                Report.write(project, png, file.toPath());
            } else {
                Files.write(file.toPath(), png);
            }
            status.setText("已导出到 " + file);
        } catch (IOException | RuntimeException ex) {
            notifyUser("导出失败", ex.getMessage());
        }
    }

    private void notifyUser(String title, String text) {
        status.setText(title);
        Alert alert = new Alert(Alert.AlertType.ERROR, text);
        alert.initOwner(stage);
        alert.setHeaderText(title);
        alert.showAndWait();
    }
}
