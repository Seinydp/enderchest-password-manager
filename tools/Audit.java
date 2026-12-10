import com.sun.source.tree.*;
import com.sun.source.util.*;
import javax.tools.*;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;

/** Проверка: методы без JavaDoc и методы с телом длиннее 30 строк. */
public class Audit {
    public static void main(String[] args) throws Exception {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        StandardJavaFileManager fm = compiler.getStandardFileManager(null, null, null);
        List<Path> files;
        try (Stream<Path> s = Files.walk(Path.of(args[0]))) {
            files = s.filter(p -> p.toString().endsWith(".java")).sorted().toList();
        }
        JavacTask task = (JavacTask) compiler.getTask(null, fm, null, List.of("-proc:none"), null,
                fm.getJavaFileObjectsFromPaths(files));
        DocTrees docs = DocTrees.instance(task);
        SourcePositions pos = docs.getSourcePositions();
        List<String> noDoc = new ArrayList<>();
        List<String> tooLong = new ArrayList<>();
        int[] total = {0};
        for (CompilationUnitTree unit : task.parse()) {
            String file = Path.of(unit.getSourceFile().toUri()).getFileName().toString();
            new TreePathScanner<Void, Void>() {
                private String owner = "";
                @Override public Void visitClass(ClassTree c, Void v) {
                    String prev = owner; owner = c.getSimpleName().toString();
                    super.visitClass(c, v); owner = prev; return null;
                }
                @Override public Void visitMethod(MethodTree m, Void v) {
                    total[0]++;
                    String name = owner + "." + (m.getName().contentEquals("<init>") ? owner + "()" : m.getName() + "()");
                    if (docs.getDocComment(getCurrentPath()) == null) noDoc.add(file + " : " + name);
                    if (m.getBody() != null) {
                        LineMap lm = unit.getLineMap();
                        long lines = lm.getLineNumber(pos.getEndPosition(unit, m.getBody()))
                                - lm.getLineNumber(pos.getStartPosition(unit, m.getBody())) + 1;
                        if (lines > 30) tooLong.add(lines + " lines : " + file + " : " + name);
                    }
                    return super.visitMethod(m, v);
                }
            }.scan(unit, null);
        }
        System.out.println("TOTAL METHODS: " + total[0]);
        System.out.println("WITHOUT JAVADOC: " + noDoc.size());
        noDoc.forEach(x -> System.out.println("  " + x));
        System.out.println("BODY LONGER THAN 30 LINES: " + tooLong.size());
        tooLong.forEach(x -> System.out.println("  " + x));
    }
}
