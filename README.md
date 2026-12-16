# JAVA-LINT

Project-wide Java auditing by riege (Melon-Trick), licensed under the MIT license. The engine parses Java with the JDK compiler API and runs a registry of independent source rules. The Gradle plugin also runs SonarLint headlessly on each Java source set with the project's classpath.

## Run the audit

Build with JDK 27. The plugin and CLI remain compatible with Java 25. `gradlew check --continue` runs the project rules, SonarLint and the existing verification tasks. The project-rule report is at `build/reports/java-lint/findings.json`. SonarLint retains its own source-set reports.

`gradlew javaLint` runs the shared project rules on their own. The standalone engine writes the same JSON report and exits unsuccessfully when it finds violations.

Run `gradlew :java-lint-engine:installDist` to install the standalone launcher and its
runtime dependencies under `modules/engine/build/install/java-lint-engine`. From its
`bin` directory, run `java-lint-engine <project-directory> <json-report>` on Linux or
macOS, or `java-lint-engine.bat <project-directory> <json-report>` on Windows. The
standalone audit scans Java files on disk, including those outside active Gradle
source sets.

The Gradle plugin derives custom test source sets from the outputs of registered
`Test` tasks, and uses those roles in the project rules and SonarLint. The type
usage rules also read service provider files and mixin configurations registered
by Fabric or NeoForge. Exact resource paths and fully qualified type names keep
unrelated classes visible in the report. Test registrations count as test
usage. Gradle tracks changes to descriptors in the configured resource sets,
and the standalone launcher discovers resource directories in the project.

Minecraft imports belong in adapter source roots. Set the project-relative roots on the
Gradle JavaLintTask property `minecraftAdapterRoots` or pass them after the report path
in the standalone CLI. Each root applies only to its own subtree.

The duplicate-constant rule compares literal values and evaluates literal
arithmetic, integer bitwise operations and shifts, unary signs and complements,
and primitive casts. For example, `1 << 8` matches `256`, and
`(byte) 383 + " octets"` matches `"127 octets"`. Numeric promotions and overflow
follow Java at each operator before any enclosing string conversion. Calls,
unresolved names, conditional expressions and integer division by zero stay
outside this comparison. Duplicate statement sequences are reported across
blocks and `switch` case groups and for separate occurrences within the same
statement list. Each list reports its first repeat and continues indexing later
sequences so other lists can refer to them.

The service-locator rule permits direct lookups on assembly method parameters
in assembly types. Lookups on stored registries and calls inside callbacks
remain review findings even within an assembly type.

The enum review rule points to switches with at least three string case values.
It also recognizes constant names, static imports and constant expressions using
the Java compiler and the compile classpath supplied by Gradle. Enum and numeric
switches do not receive this finding. The maintainer can choose between an enum
for a closed set and a registry for values supplied by providers.

The version-catalog review recognizes identifiers assembled from constant
expressions and distinct entries stored in fields of the same Java type.
For string fields, it also resolves compile-time values built from imported or
qualified constants using the declaring source set's classpath. The same check
reads constant-backed labels in switch statements and expressions, including a
mix of literals and named constants. Values that are missing or differ in any
source set containing the same label remain unresolved. For
separate fields the rule looks for an explicit version marker, a dotted version
or a version with a variant suffix. Bare numeric field suffixes also describe
positions, dimensions and fixture IDs.

## Add a rule

Extend `JavaRule` for cross-file checks or `SourceRule` for checks on each compilation unit. Register the rule once in `ProjectRules`. Give deterministic findings a file and location. Use review findings for cases where the parser can point to evidence but a maintainer needs to decide whether an abstraction fits.

SonarLint and project rules have distinct sources of evidence. A failed parse and inline strings in executable bodies are violations. Named numeric declarations and annotation metadata have their own scope. Review findings identify values and abstractions that need an ownership decision, including unnamed numeric values and distinct versions from the same hardcoded catalog.
