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

    private List<Finding> audit(String source) throws IOException {
        Files.writeString(this.root.resolve(FIXTURE_FILE), source);
        JavaRuleRegistry registry = new JavaRuleRegistry(List.of(new HardcodedCatalogRule()));
        return new JavaProjectAudit(registry).audit(this.root).findings();
    }

}
