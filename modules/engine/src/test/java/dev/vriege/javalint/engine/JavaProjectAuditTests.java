/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.engine;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import dev.vriege.javalint.api.Finding;
import dev.vriege.javalint.rules.ProjectRules;
import dev.vriege.javalint.rules.architecture.MinecraftTypeBoundaryRule;
import dev.vriege.javalint.rules.duplication.DuplicateConstantRule;
import dev.vriege.javalint.rules.duplication.DuplicateMethodRule;
import dev.vriege.javalint.rules.style.EnumCandidateRule;
import dev.vriege.javalint.rules.style.HardcodedCatalogRule;
import dev.vriege.javalint.rules.style.MagicNumberRule;
import dev.vriege.javalint.rules.style.StringInMethodRule;
import dev.vriege.javalint.rules.style.UnusedImportRule;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JavaProjectAuditTests {

    private static final String FIRST_FILE = "First.java";

    private static final String SECOND_FILE = "Second.java";

    private static final String FIXTURE = """
            import java.util.List;
            import java.util.Set;
            class First {
                static final String LABEL = "shared caption";
                String pick(String id) {
                    return switch (id) {
                        case "provider-1" -> "one";
                        case "provider-2" -> "two";
                        case "provider-3" -> "three";
                        default -> LABEL;
                    };
                }
                int duplicate(int value) {
                    int adjusted = value + 1;
                    adjusted *= 2;
                    return adjusted - value;
                }
            }
            """;

    private static final String SECOND = """
            class Second {
                static final String OTHER_LABEL = "shared caption";
                int copy(int value) {
                    int adjusted = value + 1;
                    adjusted *= 2;
                    return adjusted - value;
                }
            }
            """;

    private static final String CLEAN = """
            import java.util.List;

            /** See {@link List} for related collection types. */
            class First {
                static final String LABEL = "label";
                String value() {
                    return LABEL;
                }
            }
            """;

    private static final String ADAPTER = "adapter";
    private static final String KERNEL = "kernel";
    private static final String HOST_REFERENCE = """
            package example;
            import net.minecraft.client.Minecraft;
            class Client {
                Minecraft client;
            }
            """;

    private static final String SERIALIZABLE = """
            class First implements java.io.Serializable {
                private static final long serialVersionUID = 1L;
            }
            class Second implements java.io.Serializable {
                private static final long serialVersionUID = 1L;
            }
            """;

    private static final String COMPOSED_CONSTANTS = """
            class First {
                static final String AUDIT = "audit-true7";
                static final String COUNT = "14 units";
            }

            @interface Second {
                String REPEATED = ("audit" + '-') + true + 7;
                String DIFFERENT = "audit-false" + 7;
                String RUNTIME = System.getProperty("audit") + "true7";
                String GROUPED = 7 + (7 + " units");
            }
            """;

    private static final long COMPOSED_CONSTANT_LINE = 7;

    private static final String NUMERIC_CONSTANTS = """
            class First {
                static final String INT_TOTAL = "14 units";
                static final String CHAR_TOTAL = "66 tags";
                static final String WRAPPED_TOTAL = "-2147483648 wrapped";
                static final String LONG_TOTAL = "2147483648 widened";
                static final String FLOAT_TOTAL = "1.6777216E7 rounded";
                static final String DOUBLE_TOTAL = "1.6777217E7 precise";
                static final String SIGNED_ZERO = "-0.0 signed";
                static final int CAPACITY = 5;
            }
            interface Second {
                String INT_RESULT = 7 + 7 + " units";
                String CHAR_RESULT = 'A' + 1 + " tags";
                String WRAPPED_RESULT = 2_147_483_647 + 1 + " wrapped";
                String LONG_RESULT = 2_147_483_647 + 1L + " widened";
                String FLOAT_RESULT = 16_777_216f + 1 + " rounded";
                String DOUBLE_RESULT = 16_777_216f + 1d + " precise";
                String ZERO_RESULT = -(+0.0f) + " signed";
                int CAPACITY = 2 + 3;
                String RUNTIME = Integer.parseInt("7") + 7 + " units";
                String GROUPED = 7 + (7 + " units");
                String NULL_OPERAND = null + " signed";
            }
            """;

    private static final List<Long> FOLDED_CONSTANT_LINES = List.of(12L, 13L, 14L, 15L, 16L, 17L, 18L, 19L);

    private static final String EXECUTABLE_LITERALS = """
            import java.util.function.Supplier;
            class First {
                static final int TIMEOUT = 250;
                static final Supplier<String> DEFERRED = () -> "unowned caption";

                @Deprecated(since = "1.0")
                int timeout() {
                    final int padding = 2;
                    return TIMEOUT + padding + 60;
                }

                boolean repeatsOneVersion(String name) {
                    return "provider-9".equals(name) && !"provider-9".isEmpty();
                }
            }
            """;

    private static final int CROSS_FILE_FIXTURE_COUNT = 2;

    private static final long DUPLICATE_METHOD_LINE = 3;

    private static final long LAMBDA_LITERAL_LINE = 4;

    private static final long REPEATED_LITERAL_LINE = 13;

    private static final long INLINE_NUMBER_LINE = 9;

    @TempDir
    Path root;

    @Test
    void reportsRulesAcrossTheWholeProject() throws IOException {
        Files.writeString(this.root.resolve(FIRST_FILE), FIXTURE);
        Files.writeString(this.root.resolve(SECOND_FILE), SECOND);

        AuditReport report = new JavaProjectAudit(ProjectRules.standard()).audit(this.root);
        Set<String> rules = report.findings().stream().map(Finding::rule).collect(Collectors.toSet());

        assertEquals(CROSS_FILE_FIXTURE_COUNT, report.sourceFiles());
        assertTrue(rules.containsAll(Set.of(StringInMethodRule.RULE_ID, DuplicateConstantRule.RULE_ID, DuplicateMethodRule.RULE_ID,
                UnusedImportRule.RULE_ID, EnumCandidateRule.RULE_ID, HardcodedCatalogRule.RULE_ID)));
        assertTrue(report.findings().stream().filter(finding -> finding.rule().equals(DuplicateMethodRule.RULE_ID))
            .allMatch(finding -> finding.file().equals(SECOND_FILE) && finding.line() == DUPLICATE_METHOD_LINE));
    }

    @Test
    void confinesMinecraftReferencesToTheDeclaredAdapterRoot() throws IOException {
        Path adapter = Files.createDirectory(this.root.resolve(ADAPTER));
        Path kernel = Files.createDirectory(this.root.resolve(KERNEL));
        Files.writeString(adapter.resolve(FIRST_FILE), HOST_REFERENCE);
        Files.writeString(kernel.resolve(SECOND_FILE), HOST_REFERENCE);

        AuditReport report = new JavaProjectAudit(ProjectRules.standard(List.of(Path.of(ADAPTER)))).audit(this.root);
        List<String> violations = report.findings().stream()
            .filter(finding -> finding.rule().equals(MinecraftTypeBoundaryRule.RULE_ID))
            .map(Finding::file)
            .toList();

        assertEquals(List.of(Path.of(KERNEL, SECOND_FILE).toString()), violations);
    }

    @Test
    void preservesIndependentPerClassSerializationVersions() throws IOException {
        Files.writeString(this.root.resolve(FIRST_FILE), SERIALIZABLE);
        AuditReport report = new JavaProjectAudit(ProjectRules.standard()).audit(this.root);
        assertTrue(report.findings().stream().noneMatch(finding -> finding.rule().equals(DuplicateConstantRule.RULE_ID)));
    }

    @Test
    void comparesLiteralConcatenationToDeclaredValuesAcrossTypeKinds() throws IOException {
        Files.writeString(this.root.resolve(FIRST_FILE), COMPOSED_CONSTANTS);
        AuditReport report = new JavaProjectAudit(ProjectRules.standard()).audit(this.root);
        assertEquals(List.of(COMPOSED_CONSTANT_LINE), lines(report, DuplicateConstantRule.RULE_ID));
    }

    @Test
    void foldsNumericLiteralAdditionBeforeStringConversion() throws IOException {
        Files.writeString(this.root.resolve(FIRST_FILE), NUMERIC_CONSTANTS);
        AuditReport report = new JavaProjectAudit(ProjectRules.standard()).audit(this.root);
        assertEquals(FOLDED_CONSTANT_LINES, lines(report, DuplicateConstantRule.RULE_ID));
    }

    @Test
    void distinguishesRuntimeLiteralsFromDeclarationsAndRepeatedVersionNames() throws IOException {
        Files.writeString(this.root.resolve(FIRST_FILE), EXECUTABLE_LITERALS);
        AuditReport report = new JavaProjectAudit(ProjectRules.standard()).audit(this.root);

        assertEquals(List.of(LAMBDA_LITERAL_LINE, REPEATED_LITERAL_LINE, REPEATED_LITERAL_LINE),
                lines(report, StringInMethodRule.RULE_ID));
        assertEquals(List.of(INLINE_NUMBER_LINE), lines(report, MagicNumberRule.RULE_ID));
        assertEquals(List.of(), lines(report, HardcodedCatalogRule.RULE_ID));
    }

    private static List<Long> lines(AuditReport report, String rule) {
        return report.findings().stream().filter(finding -> finding.rule().equals(rule)).map(Finding::line).toList();
    }

    @Test
    void acceptsAnOwnedConstantAndAnImportUsedInDocumentation() throws IOException {
        Files.writeString(this.root.resolve(FIRST_FILE), CLEAN);

        AuditReport report = new JavaProjectAudit(ProjectRules.standard()).audit(this.root);

        assertEquals(0, report.violations());
    }

}
