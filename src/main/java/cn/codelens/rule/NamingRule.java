package cn.codelens.rule;

import cn.codelens.model.Project.Issue;
import cn.codelens.model.Project.Type;
import java.util.List;
import java.util.Locale;

/** 本课程示例约定，只对使用英文字母的常见命名风格做静态检查。 */
public final class NamingRule implements CheckRule {
    @Override
    public void inspect(Type type, List<Issue> issues) {
        check(type.file(), type.line(), "类型命名", type.name(), "[A-Z][a-zA-Z0-9]*", "StudentCard", issues);
        for (var method : type.methods()) {
            check(type.file(), method.line(), "方法命名", method.name(), "[a-z][a-zA-Z0-9]*", "getName", issues);
        }
        for (var field : type.fields()) {
            if (field.constant()) {
                check(type.file(), field.line(), "常量命名", field.name(), "[A-Z][A-Z0-9]*(_[A-Z0-9]+)*", "MAX_SIZE", issues);
            } else {
                check(type.file(), field.line(), "字段命名", field.name(), "[a-z][a-zA-Z0-9]*", "studentId", issues);
            }
        }
    }

    private void check(String file, int line, String rule, String name, String pattern,
                       String example, List<Issue> issues) {
        if (!name.matches(pattern)) {
            String candidate = suggest(name, rule);
            String message = candidate.matches(pattern) ? name + " 建议改为 " + candidate
                    : name + " 建议采用 " + example + " 的命名格式";
            issues.add(new Issue(file, line, rule, message, false));
        }
    }

    /** 仅提供候选名；调用方需自行检查重名、可见性与外部引用。 */
    private String suggest(String name, String rule) {
        if (rule.equals("常量命名")) {
            return name.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toUpperCase(Locale.ROOT);
        }
        StringBuilder result = new StringBuilder();
        for (String word : name.split("[_$]+")) {
            if (!word.isEmpty()) {
                boolean upper = !result.isEmpty() || rule.equals("类型命名");
                char initial = word.charAt(0);
                result.append(upper ? Character.toUpperCase(initial) : Character.toLowerCase(initial));
                result.append(word.substring(1));
            }
        }
        return result.toString();
    }
}
