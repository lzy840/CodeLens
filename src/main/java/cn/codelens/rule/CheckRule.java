package cn.codelens.rule;

import cn.codelens.model.Project.Issue;
import cn.codelens.model.Project.Type;
import java.util.List;

/** 每个规则只检查一个声明，不关心源文件读取和界面。 */
public interface CheckRule {
    void inspect(Type type, List<Issue> issues);
}
