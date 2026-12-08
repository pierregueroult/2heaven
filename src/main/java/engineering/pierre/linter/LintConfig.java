package engineering.pierre.linter;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Stream;

/// Lint policy: which rules run, at which severity, which files are skipped and
/// from which severity a finding fails the run.
///
/// Read from a properties file (see the README): `failOn`, `exclude` and one
/// `rule.<name>` key per overridden rule, set to `off` or a severity.
public record LintConfig(
        Severity failOn,
        Map<String, Severity> severities,
        Set<String> disabledRules,
        List<PathMatcher> exclusions
) {
    public LintConfig {
        Objects.requireNonNull(failOn, "failOn");
        severities = Map.copyOf(severities);
        disabledRules = Set.copyOf(disabledRules);
        exclusions = List.copyOf(exclusions);
    }

    /// No overrides, no exclusions, fails on ERROR.
    public static LintConfig defaults() {
        return new LintConfig(Severity.ERROR, Map.of(), Set.of(), List.of());
    }

    /// Reads [file] and validates it against [knownRules].
    public static LintConfig load(Path file, Collection<? extends Rule> knownRules) throws IOException {
        Objects.requireNonNull(file, "file");
        Properties properties = new Properties();
        try (var reader = Files.newBufferedReader(file)) {
            properties.load(reader);
        }
        return fromProperties(properties, knownRules);
    }

    /// Builds a config from [properties]; unknown keys, rule names and
    /// severities throw [IllegalArgumentException].
    public static LintConfig fromProperties(Properties properties, Collection<? extends Rule> knownRules) {
        Objects.requireNonNull(properties, "properties");
        Objects.requireNonNull(knownRules, "knownRules");
        Set<String> names = new HashSet<>();
        knownRules.forEach(rule -> names.add(rule.name()));
        Map<String, Severity> severities = new HashMap<>();
        Set<String> disabled = new HashSet<>();
        for (String key : properties.stringPropertyNames()) {
            if (key.startsWith("rule.") && names.contains(key.substring(5))) {
                String value = properties.getProperty(key).trim();
                if (value.equalsIgnoreCase("off")) {
                    disabled.add(key.substring(5));
                } else {
                    severities.put(key.substring(5), severity(value));
                }
            } else if (!key.equals("failOn") && !key.equals("exclude")) {
                throw new IllegalArgumentException("Unknown configuration key: " + key);
            }
        }
        List<PathMatcher> exclusions = Stream.of(properties.getProperty("exclude", "").split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .map(value -> FileSystems.getDefault().getPathMatcher("glob:" + value))
                .toList();
        return new LintConfig(severity(properties.getProperty("failOn", "ERROR")),
                severities, disabled, exclusions);
    }

    /// A linter running [rules] minus the disabled ones, each reporting at its
    /// configured severity.
    public Linter linter(Collection<? extends Rule> rules) {
        Objects.requireNonNull(rules, "rules");
        return new Linter(rules.stream()
                .filter(rule -> !disabledRules.contains(rule.name()))
                .map(rule -> severities.containsKey(rule.name())
                        ? new OverriddenSeverityRule(rule, severities.get(rule.name()))
                        : rule)
                .toList());
    }

    /// Whether [relativePath] matches one of the `exclude` globs.
    public boolean isExcluded(Path relativePath) {
        Objects.requireNonNull(relativePath, "relativePath");
        return exclusions.stream().anyMatch(matcher -> matcher.matches(relativePath));
    }

    /// Whether [violation] is at or above the `failOn` threshold.
    public boolean isFailure(LintViolation violation) {
        Objects.requireNonNull(violation, "violation");
        return violation.severity().compareTo(failOn) >= 0;
    }

    private static Severity severity(String value) {
        return Severity.valueOf(value.trim().toUpperCase(Locale.ROOT));
    }

    /// Runs [delegate] and reports its findings at [severity].
    private record OverriddenSeverityRule(Rule delegate, Severity severity) implements Rule {

        @Override
        public String name() {
            return delegate.name();
        }

        @Override
        public String description() {
            return delegate.description();
        }

        @Override
        public Severity defaultSeverity() {
            return severity;
        }

        @Override
        public List<LintViolation> check(LintContext context) {
            return delegate.check(context).stream()
                    .map(v -> new LintViolation(v.path(), v.ruleName(), severity, v.line(), v.column(), v.message()))
                    .toList();
        }
    }
}
