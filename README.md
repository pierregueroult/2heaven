# 2heaven

[![release](https://img.shields.io/github/v/release/pierregueroult/2heaven)](https://github.com/pierregueroult/2heaven/releases/latest)
[![lint](https://github.com/pierregueroult/2heaven/actions/workflows/lint.yml/badge.svg)](https://github.com/pierregueroult/2heaven/actions/workflows/lint.yml)

A Java linter that flags what a strict code review would flag. It ships as a single jar, attached to each [GitHub release](https://github.com/pierregueroult/2heaven/releases/latest).

- 37 built-in rules; ERROR is kept for bugs and broken contracts, so the default run fails only on those.
- Runs as a command-line tool: no build-tool plugin and no code in the project it checks.
- The same jar is a library, for tools that want the findings as objects.
- Three rules resolve types across the project's own sources instead of guessing from names.
- `--format github` turns findings into annotations on the pull request diff.

The jar from the release is the only distribution: 2heaven is not published to Maven Central. It needs Java 27 or later.

## Quick start

```bash
curl -sL -o 2heaven.jar \
  https://github.com/pierregueroult/2heaven/releases/download/v0.4.0/2heaven-0.4.0.jar
java -jar 2heaven.jar src/main/java
```

The exit code is `0` when nothing reaches the failure threshold and `1` when something does. See [GitHub Actions](#in-github-actions) to run it on every pull request.

## Built-in rules

| Rule | Severity | What it flags |
|---|---|---|
| `require-non-null-object-param` | WARNING | Object parameters that should be `@NonNull` / null-checked |
| `non-delegating-constructor-super-last` | WARNING | Non-delegating constructors not calling `super()` last |
| `no-stream-side-effects` | WARNING | Side effects inside stream pipelines |
| `no-empty-catch` | ERROR | Empty `catch` blocks |
| `no-catch-generic-exception` | ERROR | Catching `Exception`/`Throwable`/`RuntimeException` |
| `no-print-stack-trace` | WARNING | `printStackTrace()` calls |
| `no-swallow-interrupted-exception` | ERROR | Swallowed `InterruptedException` |
| `no-deprecated-thread-control` | ERROR | `Thread.stop/suspend/resume` on a `Thread` receiver (removed, unsafe) |
| `no-raw-types` | ERROR | Raw types |
| `no-unchecked-cast` | ERROR | Unchecked casts |
| `equals-without-hashcode` | ERROR | `equals()` without `hashCode()` |
| `no-string-concat-in-loop` | WARNING | String concatenation in loops |
| `prefer-try-with-resources` | WARNING | Manual `close()` instead of try-with-resources |
| `no-anonymous-class-for-lambda` | INFO | Single-method anonymous classes usable as lambdas |
| `no-mutable-static-field` | WARNING | Mutable `static` fields |
| `constructor-field-init` | WARNING | Field initializers that belong in a constructor |
| `no-wait-notify-on-this` | WARNING | `wait()`/`notify()` on `this` |
| `no-boxed-long-or-int` | WARNING | Boxed `Integer`/`Long` where `int`/`long` can be used |
| `no-stream-of-integer` | WARNING | `Stream<Integer>` (even as an intermediate step) instead of `IntStream` |
| `prefer-final-class` | WARNING | Non-`final` classes not designed for inheritance (abstract, sealed and in-file-extended classes are exempt) |
| `no-wait-outside-while-loop` | ERROR | `wait()` not inside a `while` loop on a condition (lost-notification deadlock) |
| `require-final-lock-object` | WARNING | `synchronized` monitors that are not a `private final Object` / `ReentrantLock` |
| `no-reference-identity-comparison` | ERROR | `==` / `!=` on objects instead of `equals()` (excludes null checks, enums, and `java.lang.Class` objects) |
| `no-public-mutable-fields` | WARNING | `public` non-`final` fields (breaks encapsulation) |
| `no-extends-collection` | WARNING | Extending `ArrayList`/`HashMap`/... exposes the whole collection API; prefer composition |
| `equals-overload-not-override` | ERROR | `equals(X)` with `X != Object` overloads but never overrides `equals(Object)` |
| `no-stream-just-for-foreach` | WARNING | `collection.stream().forEach(...)` instead of `collection.forEach(...)` |
| `no-stream-without-terminal-op` | ERROR | Stream pipeline with no terminal operation (lazy: computes nothing) |
| `no-map-get-null-check` | ERROR | Null-checking `map.get(key)` on a `java.util.Map` instead of `getOrDefault`/`computeIfAbsent`/`containsKey` |
| `no-null-collection-element` | WARNING | `add(null)` / `put(k, null)` on collections |
| `no-null-collection-return` | WARNING | `return null` from a Collection/Map-returning method (return an empty one) |
| `prefer-defensive-copy` | WARNING | Returning a mutable collection field directly instead of `List.copyOf`/unmodifiable view |
| `no-enum-values-in-loop` | WARNING | `for (... : Enum.values())`, which clones the array on each call |
| `prefer-instanceof-pattern` | WARNING | `instanceof` + manual cast instead of a pattern variable `instanceof T t` |
| `no-catch-and-rethrow-same` | WARNING | `catch (E e) { throw e; }`: propagate with `throws` instead |
| `enum-switch-missing-default` | WARNING | Enum switch with no `default` and not covering all constants (compiler adds a silent empty default) |
| `no-mutable-hashcode-fields` | ERROR | Mutable fields in a class overriding `hashCode()` (breaks hash-based collections) |

ERROR is reserved for bugs and broken contracts (`equals`/`hashCode`, lost
interrupts, lazy streams that never run, ...); WARNING and INFO flag style and
performance. With the default `failOn=ERROR`, only ERROR findings fail the run.

Each rule ships a fixture pair under `src/test/resources/fixtures/<rule-name>/`
(`bad.java` is flagged, `good.java` is not). `RuleFixturesTest` verifies every
rule against its pair, and the same files are the source for rule examples in
the documentation.

## Use as a command-line tool (recommended for CI)

Download the jar from the [latest release](https://github.com/pierregueroult/2heaven/releases/latest), as in the [quick start](#quick-start), and run it on files or directories:

- Accepts files and/or directories (directories are searched recursively for `.java`).
- Prints one `path:line:col: SEVERITY [rule] message` line per violation.
- Exit codes: `0` = no findings at the configured failure threshold, `1` = findings
  at or above that threshold, `2` = configuration, usage, IO, or Java parse failure.
  The default threshold is ERROR. Parse failures include source locations; files
  with invalid syntax are never silently treated as clean.
- Overlapping input paths are normalized and deduplicated.
- `--format github` prints each finding as a GitHub Actions annotation
  (`::error file=...,line=...::message`), so it shows up on the pull request diff.

### Configuration and suppressions

The CLI reads `.2heaven.properties` from the current directory when present.
Use `--config path/to/lint.properties` to select an explicit file (a missing
explicit file is an error). Unknown keys, rule names, and severity values fail.

```properties
failOn=WARNING
rule.prefer-final-class=off
rule.no-empty-catch=ERROR
exclude=target/**,**/generated/**
```

Rules accept `off`, `INFO`, `WARNING`, or `ERROR` (case insensitive).
`failOn` accepts `INFO`, `WARNING`, or `ERROR`. Exclusions are comma-separated
Java filesystem globs matched against normalized paths relative to the current
working directory. They apply only to CLI file discovery.

Suppress a finding on a class, method, constructor, or field declaration:

```java
@SuppressWarnings("2heaven:no-reference-identity-comparison")
boolean sameInstance(Object left, Object right) {
    return left == right;
}
```

Suppression covers the declaration and its nested declarations. Arrays of rule
names and `@java.lang.SuppressWarnings` are supported. `2heaven:all` suppresses
all rules within that declaration. Suppressions also work through the library
API; they never hide parse failures. Add a comment explaining intentional
exceptions.

### In GitHub Actions

```yaml
- uses: actions/setup-java@v4
  with: { distribution: temurin, java-version: 27 }
- run: curl -sL -o 2heaven.jar https://github.com/pierregueroult/2heaven/releases/download/v0.4.0/2heaven-0.4.0.jar
- run: java -jar 2heaven.jar --format github src/main/java
```

The URL is pinned to a release tag, so builds stay reproducible; change both
numbers to upgrade. Requires Java 27+ on the runner.

## Use as a library

The library is the same jar as the CLI, with no runtime dependency. Put the release jar on your classpath:

```bash
javac -cp 2heaven-0.4.0.jar MyTool.java
```

With Gradle, keep the jar in the project (for example `libs/`):

```kotlin
dependencies { implementation(files("libs/2heaven-0.4.0.jar")) }
```

With Maven, install the jar in your local repository once, then depend on it:

```bash
mvn install:install-file -Dfile=2heaven-0.4.0.jar \
  -DgroupId=engineering.pierre -DartifactId=2heaven -Dversion=0.4.0 -Dpackaging=jar
```

```xml
<dependency>
    <groupId>engineering.pierre</groupId>
    <artifactId>2heaven</artifactId>
    <version>0.4.0</version>
</dependency>
```

Then lint files:

```java
import engineering.pierre.linter.Linter;

var violations = Linter.withBuiltInRules().lint(java.nio.file.Path.of("src/main/java/Foo.java"));
```

`lint(...)` accepts single files or collections and returns `LintViolation`s
sorted by path, line and column.

To apply the same policy as the CLI (`rule.*` overrides, `off`, `failOn`,
`exclude`), load it with `LintConfig`:

```java
var rules = Linter.withBuiltInRules().rules();
var config = LintConfig.load(Path.of(".2heaven.properties"), rules);
var violations = config.linter(rules).lint(files);
boolean failed = violations.stream().anyMatch(config::isFailure);
```

## Analysis limits

Most rules inspect syntax rather than resolved types. Three rules
(`no-reference-identity-comparison`, `no-map-get-null-check`,
`no-deprecated-thread-control`) run a separate best-effort type analysis: the
file's source root, derived from its `package` declaration, is on the source
path, so types declared in other files of the project resolve. Library
classpaths are not configurable: expressions whose type cannot be resolved are
skipped, so a successful run does not certify full type coverage. Compiler
messages from this pass do not appear as raw CLI output. Syntax errors in the
main parsing pass always fail the run.

## Development

```bash
mvn verify                                                  # build and test (JDK 27)
java -jar target/2heaven-*.jar src/main/java src/test/java  # lint the linter
```

CI runs the same self-lint on every pull request (`.github/workflows/lint.yml`); the fixtures under `src/test/resources/fixtures/` break rules on purpose and stay out of it. Pushing a `v*` tag runs the release workflow, which builds the jar and attaches it to a GitHub release.

## License

Apache License 2.0, see [LICENSE](LICENSE).
