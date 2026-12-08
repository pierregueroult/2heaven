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
import java.util.List;
import java.util.function.BiConsumer;

/// Type attribution for rules that need to know the type of an expression.
///
/// Each call runs a private parse+analyze pass: the shared
/// [engineering.pierre.linter.SourceParser] stays parse-only because
/// `analyze()` rewrites the AST (e.g. it injects a synthetic `super()` into
/// empty constructors), which would corrupt the other rules. Compile errors are
/// ignored: unresolved expressions get an error type, which rules must treat as
/// unknown.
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
            JavacTask task = (JavacTask) compiler.getTask(
                    null, fileManager, new DiagnosticCollector<>(), List.of("-proc:none"), null,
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
