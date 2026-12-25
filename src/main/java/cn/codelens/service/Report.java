package cn.codelens.service;

import cn.codelens.model.Project;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;
import java.util.Base64;

/** 单文件离线报告。项目名、类型、诊断文本都先进行 HTML 转义。 */
public final class Report {
    private Report() { }

    public static void write(Project project, byte[] png, Path target) throws IOException {
        StringBuilder html = new StringBuilder("""
                <!doctype html><html lang="zh-CN"><meta charset="utf-8">
                <title>CodeLens 工程分析报告</title>
                <style>body{font:15px/1.7 'Microsoft YaHei',sans-serif;color:#19283b;max-width:1100px;
                margin:4% auto;padding:0 4%}b,h2{color:#5149bb}table{border-collapse:collapse;width:100%}
                td,th{text-align:left;border-bottom:1px solid #dee2ee;padding:8px;overflow-wrap:anywhere}
                th{background:#f1f3fa}img{max-width:100%}tr{break-inside:avoid}small{color:#586475}</style>
                <body><b>CodeLens　/　Java 工程分析报告</b><h1>
                """);
        html.append(escape(project.name())).append("</h1><p>").append(project.files().size())
                .append(" 个源文件　").append(project.types().size()).append(" 个类型　")
                .append(project.fields()).append(" 个字段　").append(project.methods())
                .append(" 个方法　").append(project.lines()).append(" 行源码</p>");
        if (png != null) {
            html.append("<h2>UML 类图</h2><img alt='类图' src='data:image/png;base64,")
                    .append(Base64.getEncoder().encodeToString(png)).append("'><p>图中保留导出时的筛选。实线表示继承，虚线表示实现。箭头指向父类型。</p>");
        }
        appendTypes(html, project);
        appendPractice(html, project);
        Files.writeString(target, html.append("</body></html>").toString());
    }

    private static void appendTypes(StringBuilder html, Project project) {
        html.append("<h2>类型清单</h2><table><tr><th>全限定名</th><th>种类</th><th>字段</th><th>方法</th><th>位置</th></tr>");
        for (var t : project.types()) {
            html.append("<tr><td>").append(escape(t.id())).append("</td><td>").append(t.kind().title)
                    .append("</td><td>").append(t.fields().size()).append("</td><td>").append(t.methods().size())
                    .append("</td><td>").append(escape(t.file())).append(":").append(t.line()).append("</td></tr>");
        }
        html.append("</table><h2>关系清单</h2>");
        for (var e : project.edges()) {
            html.append("<div>").append(escape(e.child())).append(e.implementation() ? " 实现 " : " 继承 ")
                    .append(escape(e.parent())).append("</div>");
        }
        html.append("<h2>检查结果 · ").append(project.issues().size()).append(" 项</h2><p>按英文命名示例及 ")
                .append(project.maxLines()).append(" 行方法阈值检查。解析失败的文件不参与类型统计。</p>");
        if (project.issues().isEmpty()) {
            html.append("<p>本次检查未发现问题。</p>");
        }
        for (var i : project.issues()) {
            html.append("<p><b>").append(escape(i.rule())).append("</b>　").append(escape(i.message()))
                    .append("<br><small>").append(escape(i.file())).append(":").append(i.line()).append("</small></p>");
        }
    }

    private static void appendPractice(StringBuilder html, Project project) {
        html.append("<h2>答辩练习</h2><p>先口述答案，再点击问题核对。</p>");
        for (var q : new Practice().generate(project)) {
            html.append("<details><summary>").append(escape(q.topic())).append("　")
                    .append(escape(q.prompt())).append("</summary><small>").append(escape(q.file()))
                    .append(" · 第 ").append(q.line()).append(" 行</small><p>").append(escape(q.answer()))
                    .append("</p><p>追问　").append(escape(q.followUp())).append("</p></details>");
        }
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
