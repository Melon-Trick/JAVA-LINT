/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.engine;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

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

    private List<Finding> audit(String source) throws IOException {
        Files.writeString(this.root.resolve(FIXTURE_FILE), source);
        JavaRuleRegistry registry = new JavaRuleRegistry(List.of(new HardcodedCatalogRule()));
        return new JavaProjectAudit(registry).audit(this.root).findings();
    }

}
