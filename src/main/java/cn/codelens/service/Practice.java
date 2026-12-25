package cn.codelens.service;

import cn.codelens.model.Project;
import cn.codelens.model.Project.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 离线题库。每个问题都带有可以回到源码核实的位置。 */
public final class Practice {
    public record Question(String topic, String file, int line, String prompt,
                           String answer, String followUp) { }

    public List<Question> generate(Project project) {
        List<Question> questions = new ArrayList<>();
        Map<String, Type> index = new HashMap<>();
        for (Type type : project.types()) {
            index.put(type.id(), type);
        }
        // 先从类图出题，再从单个声明和检查提示出题。
        for (Edge edge : project.edges()) {
            Type child = index.get(edge.child());
            Type parent = index.get(edge.parent());
            questions.add(relation(child, parent, edge.implementation()));
        }
        for (Type type : project.types()) {
            addDeclaration(questions, type);
            addField(questions, type);
        }
        for (Issue issue : project.issues()) {
            if (!issue.error()) {
                questions.add(new Question("代码复查", issue.file(), issue.line(),
                        "这行代码触发了哪条规则？应该怎样处理？",
                        issue.rule() + "。" + issue.message() + "。这是项目的检查建议，仍需结合实际用途判断。",
                        "怎样修改并复查？改名时有哪些引用也要一起检查？"));
            }
        }
        return questions;
    }

    private Question relation(Type child, Type parent, boolean implementation) {
        String pair = child.name() + " 和 " + parent.name();
        if (implementation) {
            return new Question("接口实现", child.file(), child.line(),
                    pair + " 是什么关系？能用接口类型接收这个对象吗？",
                    child.name() + " 通过 implements 实现 " + parent.id() + "。"
                    + "可以用接口类型的变量引用实现类对象。调用被重写的实例方法时，实际对象决定执行哪个版本。",
                    "如果另一个类也实现这个接口，调用方怎样复用同一段代码？");
        }
        String explanation = child.kind() == Kind.INTERFACE
                ? "子接口也可以同时继承多个接口。"
                : "一个类只能有一个直接父类，但可以实现多个接口。";
        return new Question("继承", child.file(), child.line(),
                pair + " 之间的实线箭头指向谁？为什么？",
                child.name() + " 通过 extends 继承 " + parent.id() + "，空心三角指向父类型。" + explanation,
                "在这个工程中，父类型声明了哪些子类型可以复用的方法？");
    }

    private void addDeclaration(List<Question> questions, Type type) {
        String name = type.name();
        String prompt = "从声明看，" + name + " 属于哪种类型？它直接声明了几个方法？";
        String answer = name + " 是" + type.kind().title + "，直接声明了 " + type.methods().size()
                + " 个方法。这里不把构造器和继承来的方法计入声明数。";
        String followUp = "如果在同一个文件里新增一个成员类，类型数和文件数会怎样变化？";
        if (type.kind() == Kind.ABSTRACT) {
            prompt = "可以直接用 new 创建 " + name + " 的对象吗？为什么？";
            answer = name + " 声明为抽象类，不能直接实例化。它可以有构造器，也可以提供具体方法供子类复用。";
            followUp = "如果具体子类还没有实现所有继承来的抽象方法，会发生什么？";
        }
        questions.add(new Question("类型声明", type.file(), type.line(), prompt, answer, followUp));
    }

    // 每个类型只选第一个符合条件的字段，避免重复考同一个知识点。
    private void addField(List<Question> questions, Type type) {
        for (Member field : type.fields()) {
            String name = type.name() + " 中的 " + field.name();
            if (field.constant()) {
                questions.add(new Question("常量", type.file(), field.line(),
                        name + " 为什么按常量检查？static 和 final 各表示什么？",
                        "检查器把接口字段或同时具有 static 和 final 的字段归为常量。"
                        + "static 表示字段属于类型，final 表示赋值后不能再次给变量赋值。",
                        "如果 final 变量引用了一个列表，还能修改列表中的元素吗？"));
                return;
            }
            if (field.signature().startsWith("- ")) {
                questions.add(new Question("封装", type.file(), field.line(),
                        name + " 在类图里为什么带减号？",
                        "减号表示 private。无关的外部类不能直接访问该字段。可以通过方法限制读取和修改方式。",
                        "如果改成 public，哪些校验可能被绕过？"));
                return;
            }
        }
    }
}
