# CodeLens 代码透镜

面向对象程序设计课程的 Java 源码分析与辅助学习系统。分析本地 UTF-8 源文件，不编译、不执行、不改写被分析的工程。

## 答辩练习

启动后点第五个标签“答辩练习”。示例有 16 题。对着源码先讲，再展开参考回答和追问，点“定位到源码”查看完整文件。返回练习页会保留当前题目。重新分析后重新生成题目。导出的 HTML 底部也能折叠查看答案。题目由本地模板和当前工程声明生成，不联网也不自动打分。

先读 [跟着一道题读源码](docs/跟着一道题读源码.md)，再用 [答辩演示与问答](docs/答辩演示与问答.md) 练习。

## 第一次运行

1. 将整个压缩包解压到可写目录，保留 lib、examples 和 out 的相对位置。
2. 在 Windows x64 上安装或选用 64 位 JDK 17 或 20。启动脚本先查 JAVA_HOME，再查本机已有的 D 盘 JDK，最后使用 PATH。其他安装位置可以通过 JAVA_HOME 指定。
3. 双击 `run.cmd`。默认载入 BookRoom。不要直接双击 JAR，启动器会配置 JavaFX 模块路径与其他依赖。
4. 在“规范检查”中查看三项命名建议，点“查看源码”跳到相应行。点“UML 类图”返回，双击卡片也能打开声明。
5. 点“打开工程”选择本项目的 `src/main/java`，勾选“只看关联类型”展示检查规则的接口与两个实现。打开整个根目录还会统计示例和测试，数字会不同。

![BookRoom 类图](docs/images/overview.png)

## 编译及验证

在项目目录用 PowerShell 运行下列命令。Windows 脚本使用 lib 下随附的依赖，无须安装 Maven。

```powershell
.\build.cmd
.\run.cmd
.\test.cmd
```

修改源码或 CSS 后先运行 build.cmd 覆盖 out/codelens.jar。test.cmd 先编译，再执行 CoreTest 和 UiTest 两个带断言的入口。测试项目、数据库和截图均位于 out。UiTest 使用 JavaFX 软件渲染，不显示桌面窗口。out 可以重新生成。

## 在 IntelliJ IDEA 演示

使用 File → Open 选择解压后包含 CodeLens.iml 和 .idea 的整个 CodeLens 文件夹。项目使用本地依赖，不需要导入 pom.xml。若换电脑后提示 JDK 未定义，在 File → Project Structure → Project 选择本机 64 位 JDK 17 或 20。

1. 按 Alt+1 显示工程树，展开 src/main/java/cn/codelens。也可按两次 Shift 搜索 Main.java。
2. 在顶部运行配置选择 CodeLens，按 Shift+F10 从源码编译启动 BookRoom。演示时保留 IDEA 窗口，切回去即可讲解源码。
3. 打开 service/Practice.java，在 questions.add(relation(...)) 左侧单击设置断点。选择 CodeLens，按 Shift+F9 调试，观察 child、parent 与 edge。第一条是 Book 继承 Item，按 F9 后第二条是 Book 实现 Borrowable。再次点击左侧断点取消它，再按 F9 继续。
4. 切换到 CodeLens - 分析自身 并运行，程序会直接分析 src/main/java。选择 CodeLens - 核心测试 则在 IDEA 控制台显示测试结果。
5. 若提示缺少 JavaFX 运行组件，确认使用名为 CodeLens 的共享运行配置。保留目录中的 lib/fx。测试类有自己的 main 入口，不依赖 JUnit。

pom.xml 供另行使用 Maven 时选用。

## 阅读顺序

| 文件 | 建议关注 |
|---|---|
| src/main/java/cn/codelens/Main.java | 初次装载示例和主窗口 |
| model/Project.java | 源文件、类型、成员、关系、问题的记录类 |
| service/Analyzer.java | 目录遍历、语法解析、成员提取、父类型匹配 |
| service/Practice.java、ui/PracticeView.java | 从真实声明出题、展示和定位 |
| rule/CheckRule.java、NamingRule.java、LengthRule.java | 接口、多态、命名建议与方法长度 |
| ui/Workspace.java、Diagram.java、Statistics.java | 工作台、类型卡片与折线、分布统计 |
| dao/HistoryDao.java、service/Report.java | 最近工程与离线 HTML 报告 |

除入口外均相对于 src/main/java/cn/codelens。样例在 examples/BookRoom，保留了三个用于演示的命名问题。不要将演示样本当作生产代码。

## 使用范围

- 适用于单个课程工程，按 Java 17 语法解析。只扫描扩展名为 .java 的普通文件，不跟随符号链接。默认跳过 target、out、build、node_modules 和常见工具目录。大于 2 MiB 的单文件会提示并跳过。
- 图中包含顶层类型与直接或间接嵌套的成员类型。显示声明字段和方法，不含构造器、局部类、匿名类和编译器生成的方法。记录组件按字段计入。UML 的 +、-、#、~ 分别代表公有、私有、受保护和包可见。
- 只画当前工程中按名称匹配的 extends 和 implements 关系。无完整的编译器符号解析，复杂导入、生成代码、外部类型可能缺边或误判。手动拖动能处理重叠，重排恢复自动布局。布局和方法阈值不跨会话保存。
- 规则检查覆盖四种英文命名及方法行数。提示不等同于编译错误。默认上限 40 行，按声明开始至结束的物理行计算，含注释和空行。候选名需自行检查冲突及引用。
- 最近工程使用用户目录下 .codelens/history.db，保存路径、时间、类型数和提示数。菜单显示最近十个不同路径。导出的 HTML 可直接离线阅读，包含当前类图和全部类型清单。分享前检查类型和文件名是否适合公开。

## 随附依赖

JavaParser Core 3.26.3、OpenJFX 17.0.12（base、graphics、controls、swing 的 Windows x64 包）、SQLite JDBC 3.46.1.0、SLF4J API 与 NOP 2.0.16。依赖来自 Maven Central，完整坐标见 pom.xml，原始 JAR 未修改。未捆绑 JDK。

- [JavaParser](https://github.com/javaparser/javaparser)
- [OpenJFX](https://github.com/openjdk/jfx)
- [SQLite JDBC](https://github.com/xerial/sqlite-jdbc)
- [SLF4J](https://www.slf4j.org/)
