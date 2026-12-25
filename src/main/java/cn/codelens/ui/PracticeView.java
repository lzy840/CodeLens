package cn.codelens.ui;

import cn.codelens.model.Project;
import cn.codelens.service.Practice;
import cn.codelens.service.Practice.Question;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import static cn.codelens.ui.UI.*;

/** 切换题目后先隐藏答案；跳到源码再返回时，保留当前题目。 */
final class PracticeView extends BorderPane {
    private final List<Question> questions;
    private final Map<String, Project.Source> files;
    private final BiConsumer<String, Integer> open;
    private int current = 0;

    PracticeView(Project project, Map<String, Project.Source> files, BiConsumer<String, Integer> open) {
        this.files = files;
        this.open = open;
        questions = new Practice().generate(project);
        if (questions.isEmpty()) {
            setCenter(new Label("暂无可练习的声明，请检查解析提示或打开示例工程。"));
            return;
        }
        showQuestion();
    }

    private void showQuestion() {
        Question q = questions.get(current);
        Label progress = label("第 " + (current + 1) + " / " + questions.size() + " 题", "section-title");
        Button previous = button("上一题", "outline", () -> move(-1));
        previous.setDisable(current == 0);
        Button next = button(current == questions.size() - 1 ? "回到首题" : "下一题", "primary", () -> move(1));
        HBox header = new HBox(14, progress, label(q.topic(), "pill"), spacer(), previous, next);
        header.setAlignment(Pos.CENTER_LEFT);
        header.getStyleClass().add("tools");
        setTop(header);

        Label prompt = wrap(q.prompt(), "question");
        Button jump = button("定位到源码  ›", "text-btn", () -> open.accept(q.file(), q.line()));
        Label position = wrap(q.file() + "   ·   第 " + q.line() + " 行", "muted");
        HBox location = new HBox(8, position, spacer(), jump);
        location.setAlignment(Pos.CENTER_LEFT);
        Label snippet = wrap(excerpt(q), "excerpt");
        VBox answer = new VBox(8, label("参考回答", "section-title"), wrap(q.answer(), "normal"),
                label("老师可能追问", "section-title"), wrap(q.followUp(), "normal"));
        answer.getStyleClass().add("explanation");
        answer.setVisible(false);
        answer.managedProperty().bind(answer.visibleProperty());
        Button reveal = new Button("查看参考回答");
        reveal.getStyleClass().add("outline");
        reveal.setOnAction(event -> toggle(answer, reveal));
        reveal.setId("reveal");
        VBox content = new VBox(12, prompt, location, snippet, reveal, answer);
        content.setStyle("-fx-padding:18 26; -fx-background-color:white;");
        ScrollPane area = new ScrollPane(content);
        area.setFitToWidth(true);
        area.setFitToHeight(true);
        setCenter(area);
    }

    private void toggle(VBox answer, Button button) {
        answer.setVisible(!answer.isVisible());
        button.setText(answer.isVisible() ? "收起参考回答" : "查看参考回答");
    }

    private void move(int step) {
        current = (current + step) % questions.size();
        showQuestion();
    }

    private Label wrap(String text, String style) {
        Label label = label(text, style);
        label.setWrapText(true);
        label.setMaxWidth(Double.MAX_VALUE);
        label.setMinHeight(Region.USE_PREF_SIZE);
        return label;
    }

    private String excerpt(Question q) {
        List<String> lines = files.get(q.file()).lines();
        StringBuilder text = new StringBuilder();
        int last = Math.min(lines.size(), q.line() + 2);
        for (int number = q.line(); number <= last; number++) {
            if (number > q.line()) {
                text.append('\n');
            }
            text.append(number).append("    ").append(lines.get(number - 1));
        }
        return text.toString();
    }
}
