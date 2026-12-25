package cn.codelens;

import cn.codelens.service.Analyzer;
import cn.codelens.service.Report;
import cn.codelens.model.Project.Edge;
import cn.codelens.dao.HistoryDao;
import java.nio.file.Files;
import java.nio.file.Path;

public final class CoreTest {
    private static int count;

    private static void verify(boolean ok, String description) {
        if (!ok) {
            throw new AssertionError(description);
        }
        System.out.println("PASS  " + description);
        count++;
    }

    public static void main(String[] args) throws Exception {
        var analyzer = new Analyzer(40);
        var demo = analyzer.scan(Path.of("examples/BookRoom"));
        verify(demo.files().size() == 5 && demo.types().size() == 5, "5 sources, 5 types");
        verify(demo.methods() == 11 && demo.fields() == 7, "11 methods, 7 fields");
        verify(demo.edges().size() == 4 && demo.edges().stream().filter(Edge::implementation).count() == 2,
                "2 generalizations and 2 realizations");
        verify(demo.issues().size() == 3 && demo.issues().get(0).line() == 5, "3 intentional naming violations");
        verify(demo.issues().get(0).message().endsWith("MAX_DAYS")
                && demo.issues().get(1).message().endsWith("issueNo")
                && demo.issues().get(2).message().endsWith("getIssue"), "Suggested names");
        verify(new Analyzer(3).scan(demo.root()).issues().size() == 9, "Change threshold from 40 to 3");
        var practice = new cn.codelens.service.Practice();
        var questions = practice.generate(demo);
        verify(questions.size() == 16, "Sample question count");
        verify(questions.get(0).answer().contains("library.Item") && questions.get(0).line() == 4,
                "First question uses actual parent and line");
        verify(questions.get(1).answer().contains("library.Borrowable"), "Interface question");
        verify(questions.stream().anyMatch(q -> q.topic().equals("常量") && q.line() == 5), "Constant question");
        verify(questions.stream().anyMatch(q -> q.answer().contains("MAX_DAYS")), "Use actual naming suggestions");
        Path root = Files.createTempDirectory(Path.of("out"), "case-");
        verify(practice.generate(analyzer.scan(root)).isEmpty(), "Empty project yields no questions");
        verify(analyzer.scan(root).files().isEmpty(), "Empty directory");
        Path copy = Files.createTempDirectory(Path.of("out"), "case-");
        for (var file : demo.files()) {
            String text = Files.readString(demo.root().resolve(file.path()));
            if (file.path().endsWith("Book.java")) {
                text = text.replace(" implements Borrowable", "")
                        .replace("@Override", "");
            }
            Files.writeString(copy.resolve(Path.of(file.path()).getFileName()), text);
        }
        var changed = analyzer.scan(copy);
        verify(changed.edges().size() == 3 && practice.generate(changed).size() == 15,
                "Removing one implementation removes one link and one question");
        verify(practice.generate(new Analyzer(3).scan(demo.root())).size() == 22, "Threshold changes practice");
        Files.writeString(root.resolve("A.java"), """
                package p;
                import q.Base;
                class Child extends Base implements Local {
                    int one, two;
                    void Test() {
                        System.out.println("test");
                    }
                    class Nested extends Child {}
                }
                interface Local {}
                record Info(int id) {}
                """);
        Files.writeString(root.resolve("B.java"), "\uFEFFpackage q; public class Base {}");
        Files.writeString(root.resolve("C.java"), "package x; class Base {}");
        Files.writeString(root.resolve("bad.java"), "class Broken { int ;");
        Files.writeString(Files.createDirectory(root.resolve("target")).resolve("Copy.java"), "class Copy {}");
        var snapshot = new Analyzer(2).scan(root);
        verify(snapshot.files().size() == 4 && snapshot.types().size() == 6, "Ignore target, recover after invalid source");
        verify(snapshot.edges().contains(new Edge("p.Child", "q.Base", false)), "Explicit import and duplicate simple names");
        verify(snapshot.edges().contains(new Edge("p.Child.Nested", "p.Child", false)), "Member class");
        verify(snapshot.issues().stream().filter(i -> i.error()).count() == 1, "Syntax error reported");
        verify(snapshot.issues().stream().anyMatch(i -> i.rule().equals("方法长度") && i.line() == 5), "Method length and position");
        verify(snapshot.fields() == 3, "Multi-variable declaration and record component");
        var history = new HistoryDao(root.resolve("history.db"));
        history.save(demo);
        history.save(snapshot);
        history.save(snapshot);
        verify(history.recent().size() == 2 && history.recent().get(0).types() == 6, "SQLite re-open and deduplication");
        Path html = root.resolve("report.html");
        Report.write(snapshot, null, html);
        verify(Files.readString(html).contains("p.Child.Nested"), "HTML report");
        verify(Files.readString(html).contains("<details>") && !Files.readString(html).contains("library.Item"),
                "Offline practice follows the scanned project");
        Files.writeString(root.resolve("C.java"), "package q; class Base {}");
        verify(analyzer.scan(root).issues().stream().anyMatch(i -> i.rule().equals("重复类型")), "Duplicate type warning");
        System.out.println(count + " tests passed");
    }
}
