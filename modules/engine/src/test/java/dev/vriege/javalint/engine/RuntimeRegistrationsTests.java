/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.engine;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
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
    private static final String FABRIC = RuntimeResourceKind.FABRIC_FILE;
    private static final String NEOFORGE = "adapter/src/main/resources/META-INF/neoforge.mods.toml";
    private static final String CONFIG = "features/registered.mixins.json";

    private static final String PLUGIN_CLASS = "package example; final class Registered {}";
    private static final String OTHER_CLASS = "package example; final class Other {}";
    private static final String OTHER_PACKAGE = "package different; final class Registered {}";
    private static final String SERVICE_PROVIDER = "# Loaded by ServiceLoader\n example.Registered # provider\n";
    private static final String SERVICE_INVALID = "Registered\nexample.Other has extra tokens\n";
    private static final String FABRIC_OBJECT_REFERENCE = """
            {"mixins":[{"config":"features/registered.mixins.json","environment":"client"}]}
            """;
    private static final String FABRIC_SIMPLE_REFERENCE = """
            {"mixins":["features/registered.mixins.json"]}
            """;
    private static final String FABRIC_MISCASED_REFERENCE = """
            {"mixins":["Features/registered.mixins.json"]}
            """;
    private static final String NEOFORGE_REFERENCE = """
            modLoader = "javafml"
            [[mixins]]
            config = "features/registered.mixins.json"
            """;
    private static final String INVALID_NEOFORGE_REFERENCE = """
            mixins = ["features/registered.mixins.json"]
            """;
    private static final String MIXIN_CONFIG = """
            {"package":"example","client":["Registered"]}
            """;
    private static final String INVALID_CONFIG = """
            {"package":"example","client":["Registered"]} {"package":"different"}
            """;
    private static final String EMPTY_SERVICE = "# no providers";
    private static final String ALTERNATIVE_ROOT = "other/src/main/resources/";
    private static final String UNUSED = UnusedPackagePrivateMainTypeRule.RULE_ID;
    private static final String TEST_ONLY = TestOnlyMainTypeRule.RULE_ID;

    private final JavaProjectAudit audit = new JavaProjectAudit(new JavaRuleRegistry(
            List.of(new UnusedPackagePrivateMainTypeRule(), new TestOnlyMainTypeRule())));

    @TempDir
    Path root;

    @BeforeEach
    void prepareResourceAndSourceDirectories() throws IOException {
        for (String file : List.of(PLUGIN_JAVA, HOMONYM, RESOURCES + SERVICE, TEST_RESOURCES + SERVICE,
                RESOURCES + CONFIG, ALTERNATIVE_ROOT + CONFIG, NEOFORGE)) {
            Files.createDirectories(this.root.resolve(file).getParent());
        }
    }

    @Test
    void serviceDescriptorsUseExactProviderNamesAndRetainTheTestRole() throws IOException {
        write(PLUGIN_JAVA, PLUGIN_CLASS);
        write(HOMONYM, OTHER_PACKAGE);
        write(OTHER_JAVA, OTHER_CLASS);
        write(TEST_RESOURCES + SERVICE, SERVICE_PROVIDER);
        write(RESOURCES + SERVICE, SERVICE_INVALID);

        assertEquals(List.of(UNUSED), findings(HOMONYM));
        assertEquals(List.of(UNUSED), findings(OTHER_JAVA));
        assertEquals(List.of(TEST_ONLY), findings(PLUGIN_JAVA));

        write(RESOURCES + SERVICE, SERVICE_PROVIDER);

        assertEquals(List.of(), findings(PLUGIN_JAVA));
        assertEquals(List.of(UNUSED), findings(HOMONYM));

        write(RESOURCES + SERVICE, EMPTY_SERVICE);

        assertEquals(List.of(TEST_ONLY), findings(PLUGIN_JAVA));
    }

    @Test
    void fabricRequiresAnExactResourcePathAndAValidRegisteredConfiguration() throws IOException {
        write(PLUGIN_JAVA, PLUGIN_CLASS);
        write(RESOURCES + CONFIG, MIXIN_CONFIG);

        assertEquals(List.of(UNUSED), findings(PLUGIN_JAVA));

        write(RESOURCES + FABRIC, FABRIC_MISCASED_REFERENCE);

        assertEquals(List.of(UNUSED), findings(PLUGIN_JAVA));

        write(RESOURCES + FABRIC, FABRIC_OBJECT_REFERENCE);

        assertEquals(List.of(), findings(PLUGIN_JAVA));

        write(RESOURCES + CONFIG, INVALID_CONFIG);

        assertEquals(List.of(UNUSED), findings(PLUGIN_JAVA));
    }

    @Test
    void neoforgeCanReferenceAConfigurationFromASharedProject() throws IOException {
        write(PLUGIN_JAVA, PLUGIN_CLASS);
        write(ALTERNATIVE_ROOT + CONFIG, MIXIN_CONFIG);
        write(NEOFORGE, INVALID_NEOFORGE_REFERENCE);

        assertEquals(List.of(UNUSED), findings(PLUGIN_JAVA));

        write(NEOFORGE, NEOFORGE_REFERENCE);

        assertEquals(List.of(), findings(PLUGIN_JAVA));
    }

    @Test
    void ambiguousProductionConfigurationsDoNotMarkAClassAsUsed() throws IOException {
        write(PLUGIN_JAVA, PLUGIN_CLASS);
        write(RESOURCES + FABRIC, FABRIC_SIMPLE_REFERENCE);
        write(RESOURCES + CONFIG, MIXIN_CONFIG);
        write(ALTERNATIVE_ROOT + CONFIG, MIXIN_CONFIG);

        assertEquals(List.of(UNUSED), findings(PLUGIN_JAVA));
    }

    private List<String> findings(String source) throws IOException {
        Path expected = this.root.resolve(source);
        return this.audit.audit(this.root).findings().stream()
            .filter(finding -> this.root.resolve(finding.file()).equals(expected))
            .map(Finding::rule).toList();
    }

    private void write(String name, String content) throws IOException {
        Files.writeString(this.root.resolve(name), content);
    }

}
