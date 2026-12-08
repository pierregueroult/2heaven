package engineering.pierre.linter.rule;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.util.JavacTask;
import engineering.pierre.linter.LintContext;

import javax.lang.model.element.TypeElement;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Types;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;

/// Type attribution for rules that need to know the type of an expression.
///
/// Each call runs a private parse+analyze pass: the shared
/// [engineering.pierre.linter.SourceParser] stays parse-only because
/// `analyze()` rewrites the AST (e.g. it injects a synthetic `super()` into
/// empty constructors), which would corrupt the other rules. Compile errors are
/// ignored: unresolved expressions get an error type, which rules must treat as
/// unknown.
///
/// The file's source root, derived from its package declaration, is put on the
/// source path so types declared in other files of the project resolve too.
final class TypeAttribution {

    private TypeAttribution() {
        super();
    }

    /// Parses and attributes [context]'s file, then hands the attributed unit
    /// and its task to [scan]. Does nothing when no system compiler exists.
    static void analyze(LintContext context, BiConsumer<CompilationUnitTree, JavacTask> scan) {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            return;
        }
        try (StandardJavaFileManager fileManager =
                     compiler.getStandardFileManager(null, null, StandardCharsets.UTF_8)) {
            List<String> options = new ArrayList<>(List.of("-proc:none"));
            sourceRoot(context).ifPresent(root -> options.addAll(List.of("-sourcepath", root.toString())));
            JavacTask task = (JavacTask) compiler.getTask(
                    null, fileManager, new DiagnosticCollector<>(), options, null,
                    fileManager.getJavaFileObjects(context.path().toFile()));
            CompilationUnitTree unit = task.parse().iterator().next();
            try {
                task.analyze();
            } catch (IllegalStateException e) {
                throw new IllegalStateException("Type attribution failed for " + context.path(), e);
            }
            scan.accept(unit, task);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + context.path(), e);
        }
    }

    /// The directory the file's package lives in: `src/main/java` for
    /// `src/main/java/a/b/C.java` declaring `package a.b`, the file's own
    /// directory without a package, empty when the path does not match it.
    static Optional<Path> sourceRoot(LintContext context) {
        Path directory = context.path().toAbsolutePath().getParent();
        var packageName = context.compilationUnit().map(CompilationUnitTree::getPackageName);
        if (packageName.isEmpty()) {
            return Optional.ofNullable(directory);
        }
        List<String> segments = List.of(packageName.get().toString().split("\\."));
        for (String segment : segments.reversed()) {
            if (directory == null || directory.getFileName() == null
                    || !directory.getFileName().toString().equals(segment)) {
                return Optional.empty();
            }
            directory = directory.getParent();
        }
        return Optional.ofNullable(directory);
    }

    /// Whether [type] is a declared type that is [qualifiedName] or one of its
    /// subtypes, ignoring type arguments. Unknown types are never subtypes.
    static boolean isSubtypeOf(JavacTask task, TypeMirror type, String qualifiedName) {
        if (type == null || type.getKind() != TypeKind.DECLARED) {
            return false;
        }
        TypeElement target = task.getElements().getTypeElement(qualifiedName);
        if (target == null) {
            return false;
        }
        Types types = task.getTypes();
        return types.isSubtype(types.erasure(type), types.erasure(target.asType()));
    }
}
