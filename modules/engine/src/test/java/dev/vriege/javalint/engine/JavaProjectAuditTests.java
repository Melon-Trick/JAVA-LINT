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

    @TempDir
    Path root;

    @Test
    void reportsRulesAcrossTheWholeProject() throws IOException {
        Files.writeString(this.root.resolve(FIRST_FILE), FIXTURE);
        Files.writeString(this.root.resolve(SECOND_FILE), SECOND);

        AuditReport report = new JavaProjectAudit(ProjectRules.standard()).audit(this.root);
        Set<String> rules = report.findings().stream().map(Finding::rule).collect(Collectors.toSet());

        assertEquals(2, report.sourceFiles());
        assertTrue(rules.containsAll(Set.of(StringInMethodRule.RULE_ID, DuplicateConstantRule.RULE_ID, DuplicateMethodRule.RULE_ID,
                UnusedImportRule.RULE_ID, EnumCandidateRule.RULE_ID, HardcodedCatalogRule.RULE_ID)));
        assertTrue(report.findings().stream().filter(finding -> finding.rule().equals(DuplicateMethodRule.RULE_ID))
            .allMatch(finding -> finding.file().equals(SECOND_FILE) && finding.line() == 3));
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
    void acceptsAnOwnedConstantAndAnImportUsedInDocumentation() throws IOException {
        Files.writeString(this.root.resolve(FIRST_FILE), CLEAN);

        AuditReport report = new JavaProjectAudit(ProjectRules.standard()).audit(this.root);

        assertEquals(0, report.violations());
    }

}
