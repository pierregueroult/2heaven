package engineering.pierre.linter.rule;

import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreeScanner;
import com.sun.source.util.Trees;
import engineering.pierre.linter.LintContext;
import engineering.pierre.linter.LintViolation;
import engineering.pierre.linter.Rule;
import engineering.pierre.linter.Severity;

import java.util.ArrayList;
import java.util.List;

/// Flags `if (map.get(key) == null)` / `!= null`: `Map.get` returning null is
/// ambiguous — prefer `getOrDefault`, `computeIfAbsent` or `containsKey`.
/// Course source: 7-Collections.pdf ("map.get(clé) renvoie null, getOrDefault()
/// est mieux").
///
/// Only receivers attributed to a `java.util.Map` are flagged: null-checking
/// `get()` on an `AtomicReference`, a `WeakReference` or a `Supplier` is fine.
public final class NoMapGetNullCheckRule implements Rule {

    @Override
    public String name() {
        return "no-map-get-null-check";
    }

    @Override
    public String description() {
        return "Do not null-check map.get(key); use getOrDefault/computeIfAbsent/containsKey.";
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
            new TreeScanner<Void, Void>() {
                @Override
                public Void visitBinary(BinaryTree node, Void unused) {
                    if (node.getKind() == Tree.Kind.EQUAL_TO
                            || node.getKind() == Tree.Kind.NOT_EQUAL_TO) {
                        Tree left = node.getLeftOperand();
                        Tree right = node.getRightOperand();
                        if (isNullLiteral(left) && isMapGet(right) || isNullLiteral(right) && isMapGet(left)) {
                            violations.add(violation(context, node,
                                    "null-checking get(...) hides the Map.get-returns-null contract; "
                                            + "use getOrDefault/computeIfAbsent/containsKey"));
                        }
                    }
                    return super.visitBinary(node, unused);
                }

                private boolean isNullLiteral(Tree tree) {
                    return tree instanceof LiteralTree literal && literal.getValue() == null;
                }

                private boolean isMapGet(Tree tree) {
                    if (!(tree instanceof MethodInvocationTree invocation)
                            || !(invocation.getMethodSelect() instanceof MemberSelectTree select)
                            || !select.getIdentifier().contentEquals("get")) {
                        return false;
                    }
                    var receiver = trees.getTypeMirror(TreePath.getPath(unit, select.getExpression()));
                    return TypeAttribution.isSubtypeOf(task, receiver, "java.util.Map");
                }
            }.scan(unit, null);
        });
        return violations;
    }
}
