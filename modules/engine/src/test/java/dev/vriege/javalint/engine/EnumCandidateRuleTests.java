/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.engine;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.vriege.javalint.api.Finding;
import dev.vriege.javalint.api.Finding.Severity;
import dev.vriege.javalint.api.JavaRuleRegistry;
import dev.vriege.javalint.rules.style.EnumCandidateRule;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EnumCandidateRuleTests {

    private static final String MODES_FILE = "Modes.java";
    private static final String DISPATCH_FILE = "Dispatch.java";
    private static final String LINKED_FACTS = "linked-facts.json";

    private static final String UNLINKED_FACTS = "unlinked-facts.json";

    private static final String MODES = """
            package example;
            interface Modes {
                String READ = "read";
                String WRITE = "write";
            }
            """;
    private static final String CONSTANT_CASES = """
            package example;
            import static example.Modes.READ;
            class Dispatch {
                int select(String mode) {
                    final String local = "close";
                    return switch (mode) {
                        case READ, Modes.WRITE -> 1;
                        case local -> 2;
                        default -> 0;
                    };
                }
            }
            """;
    private static final String DIFFERENT_CASE_KINDS = """
            class Dispatch {
                enum Mode { READ, WRITE, CLOSE }

                int literals(String mode) {
                    switch (mode) {
                        case "read", "write", "close" -> { return 1; }
                        default -> { return 0; }
                    }
                }

                int typed(Mode mode) {
                    return switch (mode) {
                        case READ, WRITE, CLOSE -> 1;
                    };
                }

                int numeric(int mode) {
                    return switch (mode) {
                        case 1, 2, 3 -> 1;
                        default -> 0;
                    };
                }

                int twoValues(String mode) {
                    return switch (mode) {
                        case "read", "write" -> 1;
                        case null, default -> 0;
                    };
                }
            }
            """;
    private static final String NON_CONSTANT_LABEL = """
            class Dispatch {
                static final String CLOSE = System.getProperty("mode");
                int select(String mode) {
                    return switch (mode) {
                        case "read", "write", CLOSE -> 1;
                        default -> 0;
                    };
                }
            }
            """;
    private static final List<Long> CONSTANT_SWITCH_LINES = List.of(6L);
    private static final List<Long> LITERAL_SWITCH_LINES = List.of(5L);

    @TempDir
    Path root;

    @Test
    void reportsConstantsBoundThroughStaticImportsQualifiedNamesAndLocals() throws IOException {
        Files.writeString(this.root.resolve(MODES_FILE), MODES);

        List<Finding> findings = audit(CONSTANT_CASES);

        assertEquals(CONSTANT_SWITCH_LINES, findings.stream().map(Finding::line).toList());
        assertEquals(List.of(Severity.REVIEW), findings.stream().map(Finding::severity).toList());
    }

    @Test
    void reportsStringSwitchStatementsButIgnoresEnumNumericAndShortSwitches() throws IOException {
        assertEquals(LITERAL_SWITCH_LINES, audit(DIFFERENT_CASE_KINDS).stream().map(Finding::line).toList());
    }

    @Test
    void doesNotCountAStringThatIsInitializedAtRuntime() throws IOException {
        assertEquals(List.of(), audit(NON_CONSTANT_LABEL));
    }

    @Test
    void recognizesCasesFromCompiledDependenciesOnlyWhenTheSourceCanSeeThem() throws IOException {
        Path dependency = Files.writeString(this.root.resolve(MODES_FILE), MODES).toRealPath();
        Path consumer = Files.writeString(this.root.resolve(DISPATCH_FILE), CONSTANT_CASES).toRealPath();
        Path output = CompiledSourceFixture.compile(dependency, this.root);

        JavaProjectAudit audit = engine();
        assertEquals(List.of(), CompiledSourceFixture.audit(audit, this.root, consumer));
        SourceClassPath dependencies = new SourceClassPath(Set.of(consumer), List.of(output));
        List<Finding> findings = CompiledSourceFixture.audit(audit, this.root, consumer, dependencies);
        assertEquals(CONSTANT_SWITCH_LINES, findings.stream().map(Finding::line).toList());
    }

    @Test
    void matchesLiveAttributionWhenSharedSourcesUseDifferentClasspaths() throws IOException {
        Path dependency = Files.writeString(this.root.resolve(MODES_FILE), MODES).toRealPath();
        Path consumer = Files.writeString(this.root.resolve(DISPATCH_FILE), CONSTANT_CASES).toRealPath();
        Path output = CompiledSourceFixture.compile(dependency, this.root);
        SourceClassPath linked = new SourceClassPath(Set.of(consumer), List.of(output));
        SourceClassPath unlinked = new SourceClassPath(Set.of(consumer), List.of());
        Path linkedFacts = this.root.resolve(LINKED_FACTS);
        Path unlinkedFacts = this.root.resolve(UNLINKED_FACTS);
        JavaProjectAudit.writeSourceFacts(this.root, linked, linkedFacts);
        JavaProjectAudit.writeSourceFacts(this.root, unlinked, unlinkedFacts);

        List<SourceClassPath> scopes = List.of(linked, unlinked);
        List<Finding> baseline = snapshotFindings(consumer, scopes, Map.of());

        assertEquals(CONSTANT_SWITCH_LINES, baseline.stream().map(Finding::line).toList());
        assertEquals(baseline, snapshotFindings(consumer, scopes, Map.of(linked, linkedFacts, unlinked, unlinkedFacts)));
        assertEquals(baseline, snapshotFindings(consumer, scopes, Map.of(linked, linkedFacts)));
    }

    private List<Finding> snapshotFindings(Path source, List<SourceClassPath> scopes,
            Map<SourceClassPath, Path> snapshots) throws IOException {
        RegistrationInputs resources = new RegistrationInputs(Set.of(), Set.of(), Set.of());
        return engine().audit(this.root, List.of(source), Set.of(), resources, scopes, snapshots).findings();
    }

    private List<Finding> audit(String source) throws IOException {
        Files.writeString(this.root.resolve(DISPATCH_FILE), source);
        return engine().audit(this.root).findings();
    }

    private static JavaProjectAudit engine() {
        JavaRuleRegistry registry = new JavaRuleRegistry(List.of(new EnumCandidateRule()));
        return new JavaProjectAudit(registry);
    }

}
