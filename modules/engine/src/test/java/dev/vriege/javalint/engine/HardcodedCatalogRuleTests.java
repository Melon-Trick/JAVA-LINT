/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.engine;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import dev.vriege.javalint.api.Finding;
import dev.vriege.javalint.api.Finding.Severity;
import dev.vriege.javalint.api.JavaRuleRegistry;
import dev.vriege.javalint.rules.style.HardcodedCatalogRule;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HardcodedCatalogRuleTests {

    private static final List<Long> VERSIONED_CATALOG_FINDING_LINES = List.of(2L, 4L);

    private static final String FIXTURE_FILE = "Catalog.java";

    private static final String VERSIONS_FILE = "Versions.java";

    private static final String ALTERNATE = "alternate";

    private static final String CATALOG_FAMILY = "cloud/provider";

    private static final String ALTERNATE_FAMILY = "private/provider";

    private static final String VERSION_PARTS = """
            package example;
            public interface Versions {
                String FAMILY = "cloud/provider";
                int RELEASE = 6;
            }
            """;

    private static final String SWITCH_VERSIONS = """
            package example;
            public interface Versions {
                String FAMILY = "cloud/provider";
                int RELEASE = 6;
                String PRIMARY = FAMILY + '-' + RELEASE + ".2-sol";
                interface Rollout {
                    String ALTERNATE = FAMILY + '-' + RELEASE + ".2-astra";
                }
            }
            """;

    private static final String SWITCH_CATALOG = """
            package example;
            import static example.Versions.PRIMARY;
            import static example.Versions.RELEASE;
            class Catalog {
                String display(String model) {
                    return switch (model) {
                        case PRIMARY -> "primary";
                        case (Versions.FAMILY + '-' + RELEASE + ".1-terra") -> "fallback";
                        default -> model;
                    };
                }

                String legacy(String model) {
                    switch (model) {
                        case PRIMARY, Versions.Rollout.ALTERNATE: return "supported";
                        default: return model;
                    }
                }
            }
            """;

    private static final String MIXED_SWITCH_CATALOG = """
            package example;
            import static example.Versions.PRIMARY;
            class Catalog {
                String display(String model) {
                    return switch (model) {
                        case PRIMARY -> "primary";
                        case "cloud/provider-6.2-astra" -> "alternate";
                        default -> model;
                    };
                }
            }
            """;

    private static final List<Long> RESOLVED_SWITCH_LINES = List.of(5L, 13L);

    private static final List<Long> MIXED_SWITCH_LINES = List.of(4L);

    private static final String ALIASED_CATALOG = """
            package example;
            import static example.Versions.RELEASE;
            class Catalog {
                static final String FIRST = Versions.FAMILY + '-' + RELEASE + ".2-sol";
                static final String REPEATED = FIRST;
                static final String SECOND = Versions.FAMILY + '-' + RELEASE + ".2-astra";
                static final String THIRD = Versions.FAMILY + '-' + RELEASE + ".1-terra";
                static final String FROM_SERVICE = Versions.FAMILY + System.getProperty("user.name");
                static class Separate {
                    static final String FIRST = Versions.FAMILY + "-4.1-sol";
                }
            }
            """;

    private static final String SHARED_DECLARATION = """
            package example;
            import static example.Versions.RELEASE;
            class Catalog {
                static final String FIRST = Versions.FAMILY + '-' + RELEASE + ".2-sol",
                        SECOND = Versions.FAMILY + '-' + RELEASE + ".2-astra";
            }
            """;

    private static final String SINGLE_STATIC_VERSION = """
            package example;
            class Catalog {
                static final String STATIC = Versions.FAMILY + "-6.2-sol";
                static final String DYNAMIC = Versions.FAMILY + System.getProperty("user.name");
            }
            """;

    private static final List<Long> ALIASED_CATALOG_LINES = List.of(6L);

    private static final String VERSIONED_CATALOG = """
            class Catalog {
                static final String[] MODELS = {"cloud/provider-6.2-sol", "cloud/provider-6.2-astra"};

                String select(String family) {
                    return switch (family) {
                        case "base" -> "vendor-sdk-v1.2";
                        default -> "vendor-sdk-v2.0";
                    };
                }
            }
            """;

    private static final String JDK_DIGESTS = """
            import java.security.MessageDigest;

            class Catalog {
                void initialize(boolean legacy) throws Exception {
                    var digest = MessageDigest.getInstance((legacy ? "SHA-1" : "SHA-256"));
                    java.security.MessageDigest.getInstance("SHA-512");
                    digest.update("SHA-256 is required by the Java runtime".getBytes());
                }

                String diagnostic(boolean key) {
                    return key ? "provider-6.2-sol is unavailable" : "provider-6.2-astra is unavailable";
                }

                String recorded(String path) {
                    return "provider-6.2-astra".equals(path) ? "provider-6.2-astra" : "another-2";
                }
            }
            """;

    private static final String CATALOG_IN_DIGEST_CONDITION = """
            import java.security.MessageDigest;

            class Catalog {
                void initialize(String provider) throws Exception {
                    MessageDigest.getInstance(("provider-6.2-sol".equals(provider)
                            || "provider-6.2-astra".equals(provider)) ? "SHA-256" : "SHA-512");
                }
            }
            """;

    private static final String OTHER_FACTORY = """
            import java.security.MessageDigest;

            class Catalog {
                void initialize() {
                    MessageDigest.getInstance("provider-6.2-sol");
                    MessageDigest.getInstance("provider-6.2-astra");
                }

                static class MessageDigest {
                    static Object getInstance(String model) {
                        return model;
                    }
                }
            }
            """;

    private static final String SCALAR_CATALOGS = """
            class Catalog {
                static final String FIRST = "cloud/provider-" + 6 + ".2-sol";
                static final String REPEATED = "cloud/provider-6.2-sol";
                static final String SECOND = "cloud/provider-6.2-astra";
                static final String THIRD = "cloud/provider-6.1-terra";
                static final String FIRST_ADAPTER = "adapter-v8";
                static final String SECOND_ADAPTER = "adapter-v9";

                interface Presets {
                    String ALPHA = "preset-v7";
                    String BETA = "preset-v8";
                }
            }
            """;

    private static final String COMPOSED_CATALOG = """
            class Catalog {
                String[] choices() {
                    return new String[] {"provider-" + (3 * 2) + ".2-sol", "provider-" + 6 + ".2-astra"};
                }
            }
            """;

    private static final String SEPARATE_AND_DYNAMIC_VALUES = """
            class Catalog {
                static final String FIRST = "vendor-1";
                static final String DYNAMIC = System.getProperty("vendor-2");
                static final String SHA_1 = "SHA-1";
                static final String SHA_256 = "SHA-256";
                static final String FIRST_CALL = "search-1";
                static final String SECOND_CALL = "search-2";
                static final String WIDE_CAPTURE = "theme-1200";
                static final String NARROW_CAPTURE = "theme-180";
                static final String SOURCE_ARCHIVE = "data-1-sources.jar";
                static final String RUNTIME_ARCHIVE = "data-1.jar";

                static class Other {
                    static final String THIRD = "vendor-3";
                }

                String label(boolean enabled) {
                    return enabled ? "vendor-4" + " available" : "vendor-5" + " active";
                }

                String scoped() {
                    Object child = new Object() {
                        String version() {
                            return "vendor-6";
                        }
                    };
                    return "vendor-7";
                }
            }
            """;

    private static final String COMPOSED_DIGESTS = """
            import java.security.MessageDigest;

            class Catalog {
                void initialize(boolean compatibility) throws Exception {
                    MessageDigest.getInstance(compatibility ? "SHA-" + 1 : ("SHA-" + 256));
                    MessageDigest.getInstance("SHA-" + 512);
                }
            }
            """;

    private static final List<Long> SCALAR_CATALOG_LINES = List.of(4L, 7L, 11L);

    private static final List<Long> COMPOSED_CATALOG_LINES = List.of(2L);

    @TempDir
    Path root;

    @Test
    void reportsDistinctCatalogEntriesInDeclarationsAndExecutableCode() throws IOException {
        List<Finding> findings = audit(VERSIONED_CATALOG);

        assertEquals(VERSIONED_CATALOG_FINDING_LINES, findings.stream().map(Finding::line).toList());
        assertEquals(List.of(Severity.REVIEW, Severity.REVIEW), findings.stream().map(Finding::severity).toList());
    }

    @Test
    void ignoresAlgorithmNamesInJdkFactoriesAndVersionNamesInDiagnosticProse() throws IOException {
        assertEquals(List.of(), audit(JDK_DIGESTS));
    }

    @Test
    void inspectsModelSelectionInADigestCondition() throws IOException {
        assertEquals(1, audit(CATALOG_IN_DIGEST_CONDITION).size());
    }

    @Test
    void stillChecksFactoriesWithTheSameSimpleClassName() throws IOException {
        assertEquals(1, audit(OTHER_FACTORY).size());
    }

    @Test
    void groupsDistinctScalarConstantsWithinTheirDeclaringType() throws IOException {
        List<Finding> findings = audit(SCALAR_CATALOGS);

        assertEquals(SCALAR_CATALOG_LINES, findings.stream().map(Finding::line).toList());
        assertEquals(SCALAR_CATALOG_LINES.size(), findings.stream().filter(finding -> finding.severity() == Severity.REVIEW)
                .count());
    }

    @Test
    void recognizesCatalogEntriesComposedFromConstantExpressions() throws IOException {
        assertEquals(COMPOSED_CATALOG_LINES, audit(COMPOSED_CATALOG).stream().map(Finding::line).toList());
    }

    @Test
    void keepsDynamicValuesNestedOwnersAndDiagnosticProseSeparate() throws IOException {
        assertEquals(List.of(), audit(SEPARATE_AND_DYNAMIC_VALUES));
    }

    @Test
    void ignoresKnownDigestIdentifiersBuiltFromLiteralExpressions() throws IOException {
        assertEquals(List.of(), audit(COMPOSED_DIGESTS));
    }

    @Test
    void recognizesCatalogFieldsBuiltFromImportedAndQualifiedConstants() throws IOException {
        Files.writeString(this.root.resolve(VERSIONS_FILE), VERSION_PARTS);

        assertEquals(ALIASED_CATALOG_LINES, audit(ALIASED_CATALOG).stream().map(Finding::line).toList());
        assertEquals(List.of(), audit(SINGLE_STATIC_VERSION));
    }

    @Test
    void distinguishesConstantFieldsDeclaredInTheSameStatement() throws IOException {
        Files.writeString(this.root.resolve(VERSIONS_FILE), VERSION_PARTS);

        assertEquals(1, audit(SHARED_DECLARATION).size());
    }

    @Test
    void recognizesImportedLabelsAndConcatenationsInBothSwitchForms() throws IOException {
        Files.writeString(this.root.resolve(VERSIONS_FILE), SWITCH_VERSIONS);

        assertEquals(RESOLVED_SWITCH_LINES, audit(SWITCH_CATALOG).stream().map(Finding::line).toList());
        assertEquals(MIXED_SWITCH_LINES, audit(MIXED_SWITCH_CATALOG).stream().map(Finding::line).toList());
    }

    @Test
    void onlyUsesSwitchValuesAgreedByEverySourceSet() throws IOException {
        Path dependency = Files.writeString(this.root.resolve(VERSIONS_FILE), SWITCH_VERSIONS);
        Path alternate = Files.createDirectory(this.root.resolve(ALTERNATE));
        Path conflicting = Files.writeString(alternate.resolve(VERSIONS_FILE),
                SWITCH_VERSIONS.replace(CATALOG_FAMILY, ALTERNATE_FAMILY));
        Path consumer = Files.writeString(this.root.resolve(FIXTURE_FILE), SWITCH_CATALOG).toRealPath();
        Set<Path> sources = Set.of(consumer);
        SourceClassPath present = new SourceClassPath(sources,
                List.of(CompiledSourceFixture.compile(dependency, this.root)));
        SourceClassPath disagreeing = new SourceClassPath(sources,
                List.of(CompiledSourceFixture.compile(conflicting, alternate)));
        SourceClassPath missing = new SourceClassPath(sources, List.of());

        JavaProjectAudit audit = engine();
        assertEquals(List.of(), CompiledSourceFixture.audit(audit, this.root, consumer, present, disagreeing));
        assertEquals(List.of(), CompiledSourceFixture.audit(audit, this.root, consumer, present, missing));
        assertEquals(RESOLVED_SWITCH_LINES, CompiledSourceFixture.audit(audit, this.root, consumer, present)
            .stream().map(Finding::line).toList());
    }

    @Test
    void onlyResolvesImportedValuesVisibleOnTheBuildClasspath() throws IOException {
        Path dependency = Files.writeString(this.root.resolve(VERSIONS_FILE), VERSION_PARTS).toRealPath();
        Path consumer = Files.writeString(this.root.resolve(FIXTURE_FILE), ALIASED_CATALOG).toRealPath();
        Path output = CompiledSourceFixture.compile(dependency, this.root);

        JavaProjectAudit audit = engine();
        assertEquals(List.of(), CompiledSourceFixture.audit(audit, this.root, consumer));
        SourceClassPath dependencies = new SourceClassPath(Set.of(consumer), List.of(output));
        List<Finding> findings = CompiledSourceFixture.audit(audit, this.root, consumer, dependencies);
        assertEquals(ALIASED_CATALOG_LINES, findings.stream().map(Finding::line).toList());
    }

    @Test
    void doesNotChooseBetweenConflictingValuesForASharedSourceFile() throws IOException {
        Path dependency = Files.writeString(this.root.resolve(VERSIONS_FILE), VERSION_PARTS);
        Path alternate = Files.createDirectory(this.root.resolve(ALTERNATE));
        Path conflicting = Files.writeString(alternate.resolve(VERSIONS_FILE),
                VERSION_PARTS.replace(CATALOG_FAMILY, ALTERNATE_FAMILY));
        Path consumer = Files.writeString(this.root.resolve(FIXTURE_FILE), ALIASED_CATALOG).toRealPath();
        Set<Path> sources = Set.of(consumer);
        SourceClassPath first = new SourceClassPath(sources,
                List.of(CompiledSourceFixture.compile(dependency, this.root)));
        SourceClassPath second = new SourceClassPath(sources,
                List.of(CompiledSourceFixture.compile(conflicting, alternate)));
        SourceClassPath missing = new SourceClassPath(sources, List.of());

        JavaProjectAudit audit = engine();
        assertEquals(List.of(), CompiledSourceFixture.audit(audit, this.root, consumer, first, second));
        assertEquals(List.of(), CompiledSourceFixture.audit(audit, this.root, consumer, first, missing));
        assertEquals(ALIASED_CATALOG_LINES, CompiledSourceFixture.audit(audit, this.root, consumer, first, first)
            .stream().map(Finding::line).toList());
    }

    private List<Finding> audit(String source) throws IOException {
        Files.writeString(this.root.resolve(FIXTURE_FILE), source);
        return engine().audit(this.root).findings();
    }

    private static JavaProjectAudit engine() {
        JavaRuleRegistry registry = new JavaRuleRegistry(List.of(new HardcodedCatalogRule()));
        return new JavaProjectAudit(registry);
    }

}
