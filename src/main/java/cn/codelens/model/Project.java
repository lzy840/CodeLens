package cn.codelens.model;

import java.nio.file.Path;
import java.util.List;

/** 一次本地分析的快照。所有行号从 1 开始，文件路径相对工程根目录。 */
public record Project(Path root, List<Source> files, List<Type> types,
                      List<Edge> edges, List<Issue> issues, int maxLines) {
    public enum Kind {
        CLASS("类", "C"), ABSTRACT("抽象类", "A"), INTERFACE("接口", "I"),
        ENUM("枚举", "E"), RECORD("记录", "R"), ANNOTATION("注解", "@");
        public final String title;
        public final String symbol;
        Kind(String title, String symbol) {
            this.title = title;
            this.symbol = symbol;
        }
    }

    public record Source(String path, List<String> lines) { }
    public record Member(String name, String signature, int line, int length, boolean constant) { }
    public record Type(String id, String name, Kind kind, String file, int line,
                       List<Member> fields, List<Member> methods) { }
    public record Edge(String child, String parent, boolean implementation) { }
    public record Issue(String file, int line, String rule, String message, boolean error) { }

    public String name() {
        return root.getFileName() == null ? root.toString() : root.getFileName().toString();
    }

    public int methods() {
        int total = 0;
        for (Type item : types) {
            total += item.methods.size();
        }
        return total;
    }

    public int fields() {
        int total = 0;
        for (Type item : types) {
            total += item.fields.size();
        }
        return total;
    }

    public int lines() {
        int total = 0;
        for (Source item : files) {
            total += item.lines.size();
        }
        return total;
    }
}
