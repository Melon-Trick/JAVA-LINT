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
import dev.vriege.javalint.rules.architecture.TestOnlyMainTypeRule;
import dev.vriege.javalint.rules.architecture.UnusedPackagePrivateMainTypeRule;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RuntimeRegistrationsTests {

    private static final String JAVA = "src/main/java/";
    private static final String RESOURCES = "src/main/resources/";
    private static final String TEST_RESOURCES = "src/test/resources/";
    private static final String PLUGIN_JAVA = JAVA + "example/Registered.java";
    private static final String OTHER_JAVA = JAVA + "example/Other.java";
    private static final String HOMONYM = JAVA + "different/Registered.java";
    private static final String SERVICE = "META-INF/services/example.Extension";
    private static final String NESTED_DESCRIPTOR = "unrelated/" + SERVICE;

    private static final String PLUGIN_CLASS = "package example; final class Registered {}";
    private static final String OTHER_CLASS = "package example; final class Other {}";
    private static final String OTHER_PACKAGE = "package different; final class Registered {}";
    private static final String SERVICE_PROVIDER = "# Loaded by ServiceLoader\n example.Registered # provider\n";
    private static final String SERVICE_INVALID = "Registered\nexample.Other has extra tokens\n";
    private static final String EMPTY_SERVICE = "# no providers";
    private static final String UNUSED = UnusedPackagePrivateMainTypeRule.RULE_ID;
    private static final String TEST_ONLY = TestOnlyMainTypeRule.RULE_ID;

    private final JavaProjectAudit audit = new JavaProjectAudit(new JavaRuleRegistry(
            List.of(new UnusedPackagePrivateMainTypeRule(), new TestOnlyMainTypeRule())));

    @TempDir
    Path root;

    @Test
    void serviceDescriptorsUseExactProviderNamesAndRetainTheTestRole() throws IOException {
        write(PLUGIN_JAVA, PLUGIN_CLASS);
        write(HOMONYM, OTHER_PACKAGE);
        write(OTHER_JAVA, OTHER_CLASS);
        write(TEST_RESOURCES + SERVICE, SERVICE_PROVIDER);
        write(RESOURCES + SERVICE, SERVICE_INVALID);
        write(RESOURCES + NESTED_DESCRIPTOR, SERVICE_PROVIDER);

        assertEquals(List.of(UNUSED), findings(HOMONYM));
        assertEquals(List.of(UNUSED), findings(OTHER_JAVA));
        assertEquals(List.of(TEST_ONLY), findings(PLUGIN_JAVA));

        write(RESOURCES + SERVICE, SERVICE_PROVIDER);

        assertEquals(List.of(), findings(PLUGIN_JAVA));
        assertEquals(List.of(UNUSED), findings(HOMONYM));

        write(RESOURCES + SERVICE, EMPTY_SERVICE);

        assertEquals(List.of(TEST_ONLY), findings(PLUGIN_JAVA));
    }

    private List<String> findings(String source) throws IOException {
        Path expected = this.root.resolve(source);
        return this.audit.audit(this.root).findings().stream()
            .filter(finding -> this.root.resolve(finding.file()).equals(expected))
            .map(Finding::rule).toList();
    }

    private void write(String name, String content) throws IOException {
        Path destination = this.root.resolve(name);
        Files.createDirectories(destination.getParent());
        Files.writeString(destination, content);
    }

}
