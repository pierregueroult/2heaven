package engineering.pierre.linter.rule;

import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreeScanner;
import com.sun.source.util.Trees;
import engineering.pierre.linter.LintContext;
import engineering.pierre.linter.LintViolation;
import engineering.pierre.linter.Rule;
import engineering.pierre.linter.Severity;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/// Flags the unsafe thread control methods `stop()`, `suspend()` and
/// `resume()`. Course source: 11b-Concurrence-Interruption-Exceptions.pdf —
/// use `interrupt()` instead.
///
/// The methods no longer exist on recent JDKs, so the call itself cannot be
/// resolved: the rule flags them when the receiver (an instance or the type
/// itself) is attributed to `java.lang.Thread` or a subclass.
public final class NoDeprecatedThreadControlRule implements Rule {

    private static final Set<String> UNSAFE_METHODS = Set.of("stop", "suspend", "resume");

    @Override
    public String name() {
        return "no-deprecated-thread-control";
    }

    @Override
    public String description() {
        return "Do not call Thread.stop/suspend/resume (deprecated for removal); use interrupt().";
    }

    @Override
    public Severity defaultSeverity() {
        return Severity.ERROR;
    }

    @Override
    public List<LintViolation> check(LintContext context) {
        List<LintViolation> violations = new ArrayList<>();
        if (context.compilationUnit().isEmpty()) {
            return violations;
        }
        TypeAttribution.analyze(context, (unit, task) -> {
            Trees trees = Trees.instance(task);
            final class ThreadControlScanner extends TreeScanner<Void, Void> {
                @Override
                public Void visitMethodInvocation(MethodInvocationTree node, Void unused) {
                    if (node.getMethodSelect() instanceof MemberSelectTree select
                            && UNSAFE_METHODS.contains(select.getIdentifier().toString())) {
                        var receiver = trees.getTypeMirror(TreePath.getPath(unit, select.getExpression()));
                        if (TypeAttribution.isSubtypeOf(task, receiver, "java.lang.Thread")) {
                            violations.add(violation(context, node, "Thread." + select.getIdentifier()
                                    + "() is deprecated and unsafe; use interrupt()"));
                        }
                    }
                    return super.visitMethodInvocation(node, unused);
                }
            }
            new ThreadControlScanner().scan(unit, null);
        });
        return violations;
    }
}
