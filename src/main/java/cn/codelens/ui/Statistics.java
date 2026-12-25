package cn.codelens.ui;

import cn.codelens.model.Project;
import cn.codelens.model.Project.Kind;
import cn.codelens.model.Project.Source;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.*;
import java.util.Comparator;
import java.util.Map;
import java.util.TreeMap;
import java.util.ArrayList;
import static cn.codelens.ui.UI.*;

final class Statistics extends ScrollPane {
    Statistics(Project project) {
        VBox column = new VBox(14);
        column.setStyle("-fx-padding: 24; -fx-background-color:white;");
        column.getChildren().addAll(label("工程概览", "section-title"),
                label(project.lines() + " 行源码，包含 " + project.fields() + " 个字段、"
                + project.methods() + " 个声明方法和 " + project.edges().size() + " 条工程内类型关系。", "help"),
                label("声明类型分布", "section-title"));
        for (Kind kind : Kind.values()) {
            int n = 0;
            for (Project.Type type : project.types()) {
                if (type.kind() == kind) {
                    n++;
                }
            }
            if (n > 0) {
                addBar(column, kind.title, n, project.types().size());
            }
        }
        column.getChildren().add(label("源文件行数 · 前 10 项", "section-title"));
        ArrayList<Source> files = new ArrayList<>(project.files());
        files.sort(Comparator.comparingInt((Source file) -> file.lines().size()).reversed());
        for (int i = 0; i < Math.min(10, files.size()); i++) {
            Source file = files.get(i);
            addBar(column, file.path(), file.lines().size(), files.get(0).lines().size());
        }
        showIssues(column, project);
        column.getChildren().add(label("行数包含注释和空行。方法统计不含构造器及自动生成的方法。", "muted"));
        setContent(column);
        setFitToWidth(true);
    }

    private void showIssues(VBox column, Project project) {
        column.getChildren().add(label("检查提示分布", "section-title"));
        Map<String, Integer> groups = new TreeMap<>();
        for (Project.Issue issue : project.issues()) {
            String rule = issue.rule();
            groups.put(rule, groups.getOrDefault(rule, 0) + 1);
        }
        for (String rule : groups.keySet()) {
            addBar(column, rule, groups.get(rule), project.issues().size());
        }
        if (groups.isEmpty()) {
            column.getChildren().add(label("无提示", "muted"));
        }

    }

    private void addBar(VBox column, String name, int n, int total) {
        Label title = label(name, "normal");
        title.setPrefWidth(260);
        title.setTooltip(new javafx.scene.control.Tooltip(name));
        ProgressBar progress = new ProgressBar((double) n / Math.max(1, total));
        progress.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(progress, Priority.ALWAYS);
        Label value = label(Integer.toString(n), "section-title");
        value.setPrefWidth(64);
        HBox row = new HBox(20, title, progress, value);
        row.setAlignment(Pos.CENTER_LEFT);
        column.getChildren().add(row);
    }
}
