package engineering.pierre.linter;

import com.sun.source.tree.Tree;

import java.util.List;

/// A single lint rule.
///
/// Implementations must be stateless and thread-safe: the [Linter] may run
/// the same rule instance concurrently over many files. To add a rule,
/// implement this interface and register the instance with the [Linter].
public interface Rule {

    /// Stable, unique, kebab-case identifier, e.g. `no-system-out`.
    String name();

    /// Human-readable summary of what the rule enforces.
    String description();

    /// Severity of this rule's findings when the configuration does not
    /// override it. ERROR is reserved for bugs and broken contracts.
    default Severity defaultSeverity() {
        return Severity.WARNING;
    }

    /// Inspects [context] and returns every violation found, possibly none.
    List<LintViolation> check(LintContext context);

    /// Convenience factory for AST-based rules: builds a [LintViolation] of
    /// this rule, at its [defaultSeverity], located at [tree]'s start position.
    default LintViolation violation(LintContext context, Tree tree, String message) {
        var position = context.lineColumnOf(tree);
        return new LintViolation(context.path(), name(), defaultSeverity(),
                position.line(), position.column(), message);
    }
}
