/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.engine;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.vriege.javalint.api.Finding;
import dev.vriege.javalint.api.JavaRuleRegistry;
import dev.vriege.javalint.rules.style.InlineQualifiedTypeRule;

import static org.junit.jupiter.api.Assertions.assertEquals;

class InlineQualifiedTypeRuleTests {

    private static final String JAVA_FILE = "Example.java";

    private static final String MODULE_FILE = "module-info.java";

    private static final String IMPORT_BINDINGS = """
            import java.util.Date;
            class Example {
                java.sql.Date sql;
                java.util.Date util;
                java.time.Instant instant = java.time.Instant.EPOCH;
            }
            """;

    private static final String SCOPED_BINDINGS = """
            class Example {
                static class Date {}
                java.sql.Date memberCollision;
                <List> void genericMethod(java.util.List<String> reference) {}
                void localScope() {
                    class List {}
                    java.util.List<String> scoped;
                }
                java.util.List<String> available;
            }
            """;

    private static final String MODULE = """
            module sample.Module {
                requires sample.Dependency;
                exports sample.Library;
                opens sample.Reflection to sample.Consumer;
                uses sample.service.Contract;
                provides sample.service.Contract with sample.impl.Provider;
            }
            """;

    private static final List<Long> IMPORTED_AND_UNBOUND = List.of(4L, 5L, 5L);

    private static final List<Long> OUTSIDE_SHADOWS = List.of(9L);

    private static final List<Long> SERVICE_NAMES = List.of(5L, 6L, 6L);

    private final JavaProjectAudit audit = new JavaProjectAudit(
            new JavaRuleRegistry(List.of(new InlineQualifiedTypeRule())));

    @TempDir
    Path root;

    @Test
    void leavesAConflictingImportedTypeQualifiedButStillChecksUnambiguousUses() throws IOException {
        assertEquals(IMPORTED_AND_UNBOUND, findings(JAVA_FILE, IMPORT_BINDINGS));
    }

    @Test
    void leavesMemberGenericAndLocalTypeShadowsQualifiedWithinTheirScope() throws IOException {
        assertEquals(OUTSIDE_SHADOWS, findings(JAVA_FILE, SCOPED_BINDINGS));
    }

    @Test
    void checksServiceTypesInModuleDescriptorsWithoutTreatingModuleAndPackageNamesAsTypes() throws IOException {
        assertEquals(SERVICE_NAMES, findings(MODULE_FILE, MODULE));
    }

    private List<Long> findings(String file, String source) throws IOException {
        Files.writeString(this.root.resolve(file), source);
        return this.audit.audit(this.root).findings().stream().map(Finding::line).toList();
    }

}
