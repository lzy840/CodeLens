package cn.codelens.rule;

import cn.codelens.model.Project.Issue;
import cn.codelens.model.Project.Type;
import java.util.List;

public record LengthRule(int limit) implements CheckRule {
    @Override
    public void inspect(Type type, List<Issue> issues) {
        for (var method : type.methods()) {
            if (method.length() > limit) {
                String message = method.name() + " 共 " + method.length() + " 行，超过 " + limit + " 行，建议拆分";
                issues.add(new Issue(type.file(), method.line(), "方法长度", message, false));
            }
        }
    }
}
