package cn.codelens.service;

import cn.codelens.model.Project;
import cn.codelens.model.Project.*;
import cn.codelens.rule.CheckRule;
import cn.codelens.rule.LengthRule;
import cn.codelens.rule.NamingRule;
import com.github.javaparser.JavaParser;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.*;
import com.github.javaparser.ast.nodeTypes.modifiers.NodeWithAccessModifiers;
import com.github.javaparser.ast.type.ClassOrInterfaceType;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;


/** 先收集工程声明，再解析父类型，结果不依赖文件扫描顺序。 */
public final class Analyzer {
    private static final Set<String> SKIP = Set.of(".git", ".idea", ".gradle", "target", "build",
            "out", "node_modules", ".settings", ".svn");
    private static final int MAX_FILE_BYTES = 2 * 1024 * 1024;
    private final JavaParser parser = new JavaParser(new ParserConfiguration()
            .setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_17));
    private final List<CheckRule> rules;
    private final int limit;

    public Analyzer(int limit) {
        if (limit < 1) {
            throw new IllegalArgumentException("方法行数上限应大于零");
        }
        this.limit = limit;
        rules = List.of(new NamingRule(), new LengthRule(limit));
    }

    /** 第一步遍历目录，第二步提取声明，最后统一连线。 */
    public Project scan(Path directory) throws IOException {
        Path root = directory.toAbsolutePath().normalize();
        if (!Files.isDirectory(root)) {
            throw new IOException("工程目录不可用，请重新选择");
        }
        List<Issue> issues = new ArrayList<>();
        List<Source> sources = new ArrayList<>();
        List<ParentRef> refs = new ArrayList<>();
        Map<String, Type> types = new LinkedHashMap<>();
        List<Path> paths = collect(root, issues);
        for (Path path : paths) {
            String file = root.relativize(path).toString().replace('\\', '/');
            try {
                if (Files.size(path) > MAX_FILE_BYTES) {
                    issues.add(new Issue(file, 1, "文件过大", "单个文件超过 2 MiB，已跳过", true));
                    continue;
                }
                CompilationUnit unit = readUnit(path, file, sources, issues);
                if (unit == null) {
                    continue;
                }
                String pkg = "";
                if (unit.getPackageDeclaration().isPresent()) {
                    pkg = unit.getPackageDeclaration().get().getNameAsString() + ".";
                }
                List<String> imports = readImports(unit);
                for (var declaration : unit.getTypes()) {
                    extract(declaration, file, pkg, imports, types, refs, issues);
                }
            } catch (IOException | RuntimeException ex) {
                issues.add(new Issue(file, 1, "读取异常", "请检查 UTF-8 编码和文件权限：" + ex.getMessage(), true));
            }
        }
        List<Edge> edges = connect(refs, types.keySet());
        issues.sort(Comparator.comparing(Issue::error).reversed().thenComparing(Issue::file)
                .thenComparingInt(Issue::line));
        return new Project(root, List.copyOf(sources), List.copyOf(types.values()), edges, List.copyOf(issues), limit);
    }

    // 普通导入保存完整名称，通配导入保留末尾的星号。
    private List<String> readImports(CompilationUnit unit) {
        List<String> names = new ArrayList<>();
        for (var item : unit.getImports()) {
            if (!item.isStatic()) {
                String name = item.getNameAsString();
                if (item.isAsterisk()) {
                    name += ".*";
                }
                names.add(name);
            }
        }
        return names;
    }

    // Book 可能排在 Item 前面。收齐所有类型之后，再查找父类型。
    private List<Edge> connect(List<ParentRef> refs, Set<String> ids) {
        Set<Edge> edges = new LinkedHashSet<>();
        for (ParentRef ref : refs) {
            Edge edge = ref.resolve(ids);
            if (edge != null) {
                edges.add(edge);
            }
        }
        return List.copyOf(edges);
    }

    private CompilationUnit readUnit(Path path, String file, List<Source> sources,
                                     List<Issue> issues) throws IOException {
        String text = Files.readString(path);
        if (text.startsWith("\ufeff")) {
            text = text.substring(1);
        }
        sources.add(new Source(file, text.lines().toList()));
        var result = parser.parse(text);
        if (result.isSuccessful()) {
            return result.getResult().orElseThrow();
        }
        for (var problem : result.getProblems()) {
            int line = 1;
            if (problem.getLocation().isPresent()) {
                var range = problem.getLocation().get().toRange();
                if (range.isPresent()) {
                    line = range.get().begin.line;
                }
            }
            issues.add(new Issue(file, line, "解析失败", problem.getMessage(), true));
        }
        return null;
    }

    private List<Path> collect(Path root, List<Issue> issues) throws IOException {
        List<Path> paths = new ArrayList<>();
        Files.walkFileTree(root, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                return !dir.equals(root) && SKIP.contains(dir.getFileName().toString())
                        ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                if (attrs.isRegularFile() && file.getFileName().toString().endsWith(".java")) {
                    paths.add(file);
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFileFailed(Path file, IOException ex) {
                issues.add(new Issue(root.relativize(file).toString(), 1, "访问失败", ex.getMessage(), true));
                return FileVisitResult.CONTINUE;
            }
        });
        paths.sort(Comparator.naturalOrder());
        return paths;
    }

    private static int line(Node node) {
        return node.getBegin().isPresent() ? node.getBegin().get().line : 1;
    }

    private static String access(NodeWithAccessModifiers<?> member, boolean inInterface) {
        if (member.isPrivate()) {
            return "- ";
        }
        if (member.isProtected()) {
            return "# ";
        }
        return member.isPublic() || inInterface ? "+ " : "~ ";
    }

    private void extract(TypeDeclaration<?> decl, String file, String prefix, List<String> imports,
                         Map<String, Type> types, List<ParentRef> refs, List<Issue> issues) {
        String name = decl.getNameAsString();
        String id = prefix + name;
        if (types.containsKey(id)) {
            issues.add(new Issue(file, line(decl), "重复类型", id + " 已在 " + types.get(id).file() + " 声明", true));
            return;
        }
        Kind kind = Kind.ANNOTATION;
        if (decl instanceof ClassOrInterfaceDeclaration c) {
            if (c.isInterface()) {
                kind = Kind.INTERFACE;
            } else if (c.isAbstract()) {
                kind = Kind.ABSTRACT;
            } else {
                kind = Kind.CLASS;
            }
            parents(c.getExtendedTypes(), id, imports, false, refs);
            parents(c.getImplementedTypes(), id, imports, true, refs);
        } else if (decl instanceof EnumDeclaration e) {
            kind = Kind.ENUM;
            parents(e.getImplementedTypes(), id, imports, true, refs);
        } else if (decl instanceof RecordDeclaration r) {
            kind = Kind.RECORD;
            parents(r.getImplementedTypes(), id, imports, true, refs);
        }
        boolean inInterface = kind == Kind.INTERFACE;
        Type type = new Type(id, name, kind, file, line(decl), fields(decl, inInterface), methods(decl, inInterface));
        types.put(id, type);
        // 同一条调用语句，分别运行命名检查和长度检查。
        for (CheckRule rule : rules) {
            rule.inspect(type, issues);
        }
        for (var member : decl.getMembers()) {
            if (member instanceof TypeDeclaration<?> nested) {
                extract(nested, file, id + ".", imports, types, refs, issues);
            }
        }
    }

    private List<Member> fields(TypeDeclaration<?> decl, boolean inInterface) {
        List<Member> fields = new ArrayList<>();
        if (decl instanceof RecordDeclaration r) {
            for (var p : r.getParameters()) {
                fields.add(new Member(p.getNameAsString(), "- " + p.getNameAsString() + " : " + p.getType(),
                        line(p), 1, false));
            }
        }
        for (var field : decl.getFields()) {
            for (var v : field.getVariables()) {
                String sig = access(field, inInterface) + v.getNameAsString() + " : " + v.getType();
                fields.add(new Member(v.getNameAsString(), sig, line(v), 1,
                        inInterface || (field.isStatic() && field.isFinal())));
            }
        }
        return List.copyOf(fields);
    }

    private List<Member> methods(TypeDeclaration<?> decl, boolean inInterface) {
        List<Member> methods = new ArrayList<>();
        for (var m : decl.getMethods()) {
            List<String> parameters = new ArrayList<>();
            for (var parameter : m.getParameters()) {
                String type = parameter.getType().toString();
                if (parameter.isVarArgs()) {
                    type += "...";
                }
                parameters.add(type);
            }
            String params = String.join(", ", parameters);
            String sig = access(m, inInterface) + m.getNameAsString() + "(" + params + ") : " + m.getType();
            // 首尾两行都属于方法，所以要加一。
            int end = m.getEnd().isPresent() ? m.getEnd().get().line : line(m);
            int length = end - line(m) + 1;
            methods.add(new Member(m.getNameAsString(), sig, line(m), length, false));
        }
        return List.copyOf(methods);
    }

    private void parents(List<ClassOrInterfaceType> parents, String child, List<String> imports,
                         boolean implementation, List<ParentRef> refs) {
        for (var parent : parents) {
            refs.add(new ParentRef(child, parent.getNameWithScope(), imports, implementation));
        }
    }

    /** 仅连接工程内能识别的父类型，不猜测外部库的声明。 */
    private record ParentRef(String child, String name, List<String> imports, boolean implementation) {
        Edge resolve(Set<String> ids) {
            String head = name.split("\\.")[0];
            for (String path : imports) {
                if (path.endsWith("." + head)) {
                    String id = path + name.substring(head.length());
                    return ids.contains(id) ? new Edge(child, id, implementation) : null;
                }
            }
            String prefix = child;
            while (prefix.contains(".")) {
                prefix = prefix.substring(0, prefix.lastIndexOf('.'));
                if (ids.contains(prefix + "." + name)) {
                    return new Edge(child, prefix + "." + name, implementation);
                }
            }
            if (ids.contains(name)) {
                return new Edge(child, name, implementation);
            }
            String candidate = null;
            for (String path : imports) {
                if (path.endsWith(".*")) {
                    String id = path.substring(0, path.length() - 1) + name;
                    if (ids.contains(id)) {
                        if (candidate != null && !candidate.equals(id)) {
                            return null; // 两个包都有同名类型，不能猜测。
                        }
                        candidate = id;
                    }
                }
            }
            return candidate == null ? null : new Edge(child, candidate, implementation);
        }
    }
}
