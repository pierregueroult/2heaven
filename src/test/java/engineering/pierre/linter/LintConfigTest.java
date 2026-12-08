package engineering.pierre.linter;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class LintConfigTest {

    private static final String SOURCE = "final class Example { public void run(Object input) {} }";

    private static LintConfig config(String... entries) {
        Objects.requireNonNull(entries);
        Properties properties = new Properties();
        for (int i = 0; i < entries.length; i += 2) {
            properties.setProperty(entries[i], entries[i + 1]);
        }
        return LintConfig.fromProperties(properties, Linter.withBuiltInRules().rules());
    }

    private static List<LintViolation> lint(LintConfig config, Path directory) throws IOException {
        Objects.requireNonNull(config);
        Objects.requireNonNull(directory);
        Path source = directory.resolve("Example.java");
        Files.writeString(source, SOURCE);
        return config.linter(Linter.withBuiltInRules().rules()).lint(source);
    }

    @Test
    void defaultsKeepRuleSeveritiesAndFailOnError(@TempDir Path directory) throws IOException {
        Objects.requireNonNull(directory);
        List<LintViolation> violations = lint(LintConfig.defaults(), directory);

        assertEquals(1, violations.size());
        assertEquals(Severity.WARNING, violations.getFirst().severity());
        assertFalse(LintConfig.defaults().isFailure(violations.getFirst()));
    }

    @Test
    void severityOverrideAndThresholdApplyThroughTheLibrary(@TempDir Path directory) throws IOException {
        Objects.requireNonNull(directory);
        LintConfig config = config("rule.require-non-null-object-param", "error", "failOn", "ERROR");
        List<LintViolation> violations = lint(config, directory);

        assertEquals(Severity.ERROR, violations.getFirst().severity());
        assertTrue(config.isFailure(violations.getFirst()));
    }

    @Test
    void disabledRuleDoesNotRun(@TempDir Path directory) throws IOException {
        Objects.requireNonNull(directory);
        assertTrue(lint(config("rule.require-non-null-object-param", "off"), directory).isEmpty());
    }

    @Test
    void exclusionsMatchRelativePaths() {
        LintConfig config = config("exclude", "target/**, **/generated/**");

        assertTrue(config.isExcluded(Path.of("target/A.java")));
        assertTrue(config.isExcluded(Path.of("src/generated/B.java")));
        assertFalse(config.isExcluded(Path.of("src/main/java/C.java")));
    }

    @Test
    void unknownKeysRulesAndSeveritiesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> config("rule.typo", "off"));
        assertThrows(IllegalArgumentException.class, () -> config("failsOn", "ERROR"));
        assertThrows(IllegalArgumentException.class, () -> config("failOn", "FATAL"));
    }
}
