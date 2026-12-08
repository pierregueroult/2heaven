package engineering.pierre.linter.cli;

import engineering.pierre.linter.LintConfig;
import engineering.pierre.linter.Linter;
import engineering.pierre.linter.LintViolation;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/// Command-line runner with explicit operational failures and configurable policy.
public final class Main {
    private static final String USAGE =
            "Usage: java -jar 2heaven.jar [--config <properties-file>] [--format text|github] <path>...";

    private Main() {
        super();
    }

    public static void main(String[] args) {
        System.exit(run(args, System.out, System.err));
    }

    /// Returns 0 for success, 1 for findings at the threshold, 2 for invalid input or analysis failure.
    public static int run(String[] args, PrintStream out, PrintStream err) {
        Objects.requireNonNull(args);
        Objects.requireNonNull(out);
        Objects.requireNonNull(err);
        try {
            return execute(args, out);
        } catch (IOException | UncheckedIOException | IllegalArgumentException | Linter.LintException e) {
            err.println(e.getMessage());
            return 2;
        }
    }

    private static int execute(String[] args, PrintStream out) throws IOException {
        List<String> roots = new ArrayList<>();
        Path configFile = Path.of(".2heaven.properties");
        boolean explicitConfig = false;
        boolean github = false;
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--help")) {
                out.println(USAGE);
                return 0;
            }
            if (args[i].equals("--config")) {
                if (++i == args.length) {
                    throw new IllegalArgumentException("--config requires a file");
                }
                configFile = Path.of(args[i]);
                explicitConfig = true;
            } else if (args[i].equals("--format")) {
                if (++i == args.length || !args[i].equals("text") && !args[i].equals("github")) {
                    throw new IllegalArgumentException("--format requires 'text' or 'github'");
                }
                github = args[i].equals("github");
            } else if (args[i].startsWith("--")) {
                throw new IllegalArgumentException("Unknown option: " + args[i]);
            } else {
                roots.add(args[i]);
            }
        }
        if (roots.isEmpty()) {
            throw new IllegalArgumentException(USAGE);
        }
        var builtInRules = Linter.withBuiltInRules().rules();
        LintConfig config = explicitConfig || Files.exists(configFile)
                ? LintConfig.load(configFile, builtInRules)
                : LintConfig.defaults();
        List<Path> files = new ArrayList<>();
        for (String root : roots) {
            try (Stream<Path> paths = Files.walk(Path.of(root))) {
                paths.filter(Files::isRegularFile)
                        .filter(path -> path.toString().endsWith(".java"))
                        .map(path -> path.toAbsolutePath().normalize())
                        .filter(path -> !config.isExcluded(relative(path)))
                        .forEach(files::add);
            }
        }
        List<Path> uniqueFiles = files.stream().distinct().sorted().toList();
        if (uniqueFiles.isEmpty()) {
            throw new IllegalArgumentException("No .java files found under the given paths after exclusions.");
        }
        List<LintViolation> violations = config.linter(builtInRules).lint(uniqueFiles);
        for (LintViolation violation : violations) {
            out.println(github ? githubAnnotation(violation) : violation.toString());
        }
        long failures = violations.stream().filter(config::isFailure).count();
        out.printf("%d violation(s) (%d at or above %s) in %d file(s)%n",
                violations.size(), failures, config.failOn(), uniqueFiles.size());
        return failures > 0 ? 1 : 0;
    }

    /// Formats [violation] as a GitHub Actions workflow command, so the finding
    /// shows up as an annotation on the pull request diff.
    private static String githubAnnotation(LintViolation violation) {
        String level = switch (violation.severity()) {
            case ERROR -> "error";
            case WARNING -> "warning";
            case INFO -> "notice";
        };
        return "::" + level
                + " file=" + escapeProperty(relative(violation.path()).toString())
                + ",line=" + violation.line()
                + ",col=" + violation.column()
                + ",title=" + escapeProperty(violation.ruleName())
                + "::" + escapeData(violation.message());
    }

    private static String escapeData(String value) {
        return value.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A");
    }

    private static String escapeProperty(String value) {
        return escapeData(value).replace(":", "%3A").replace(",", "%2C");
    }

    private static Path relative(Path path) {
        return Path.of("").toAbsolutePath().normalize().relativize(path);
    }
}
