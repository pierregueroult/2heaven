package engineering.pierre.linter.rule;

import engineering.pierre.linter.Linter;
import engineering.pierre.linter.Rule;
import engineering.pierre.linter.Severity;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

/// The "Built-in rules" table in `README.md` documents each rule's default
/// severity: it must match [Rule#defaultSeverity] for every built-in rule.
final class RuleSeverityTest {

    private static final Pattern TABLE_ROW =
            Pattern.compile("^\\| `([a-z0-9-]+)` \\| (ERROR|WARNING|INFO) \\|");

    @Test
    void readmeSeveritiesMatchDefaultSeverities() {
        Map<String, Severity> documented = documentedSeverities();
        Map<String, Severity> actual = Linter.withBuiltInRules().rules().stream()
                .collect(Collectors.toMap(Rule::name, Rule::defaultSeverity));

        assertEquals(actual, documented,
                "README.md 'Built-in rules' table is out of sync with Rule.defaultSeverity()");
    }

    private static Map<String, Severity> documentedSeverities() {
        try {
            return Files.readAllLines(Path.of("README.md")).stream()
                    .map(TABLE_ROW::matcher)
                    .filter(Matcher::find)
                    .collect(Collectors.toMap(m -> m.group(1), m -> Severity.valueOf(m.group(2))));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
