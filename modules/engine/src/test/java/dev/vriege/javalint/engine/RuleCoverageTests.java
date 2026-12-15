/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.engine;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import dev.vriege.javalint.api.Finding;
import dev.vriege.javalint.api.JavaRule;
import dev.vriege.javalint.api.JavaRuleRegistry;
import dev.vriege.javalint.rules.architecture.GenericServiceLocatorRule;
import dev.vriege.javalint.rules.architecture.UnusedPackagePrivateMainTypeRule;
import dev.vriege.javalint.rules.duplication.DuplicateLogicWindowRule;
import dev.vriege.javalint.rules.duplication.DuplicateTopLevelTypeNameRule;
import dev.vriege.javalint.rules.structure.DeepNestingRule;
import dev.vriege.javalint.rules.structure.LongMethodLogicRule;
import dev.vriege.javalint.rules.style.InlineQualifiedTypeRule;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RuleCoverageTests {

    private static final List<Long> NESTED_ELSE_IF_FINDING_LINES = List.of(6L, 10L);

    private static final String WORKER_FILE = "Worker.java";
    private static final String OTHER_WORKER = "OtherWorker.java";

    private static final String STRUCTURE = """
            class Worker {
                int work(int value) {
                    if (value > 0) {
                        while (value > 1) {
                            value--;
                        }
                    }
                    return value;
                }
            }
            """;

    private static final String SIMPLE_STRUCTURE = """
            class Worker {
                int work(int value) {
                    return value;
                }
            }
            """;

    private static final String ELSE_IF_CHAIN = """
            class Worker {
                int work(int value) {
                    if (value > 5) {
                        return 1;
                    } else if (value > 3) {
                        return 2;
                    } else if (value > 1) {
                        return 3;
                    }
                    return 4;
                }
            }
            """;

    private static final String NESTED_ELSE_IF_BODY = """
            class Worker {
                int work(int value) {
                    if (value > 5) {
                        return 1;
                    } else if (value > 3) {
                        while (value > 3) {
                            value--;
                        }
                    } else {
                        if (value > 1) {
                            return 3;
                        }
                    }
                    return value;
                }
            }
            """;

    private static final String BODY_FRAGMENT = """
            class %s {
                int work(int value) {
                    int changed = value * 2;
                    changed += 3;
                    return %s;
                }
            }
            """;

    private static final String ORIGINAL_WORKER = "Worker";
    private static final String SECOND_WORKER = "SecondWorker";
    private static final String APPLY_DISCOUNT = "changed";
    private static final String ROUND_RESULT = "changed + 1";

    private static final String LARGE_LEADING_STATEMENT = """
            class %s {
                int work(int value) {
                    int adjusted = (value * 4 + 8) / 2;
                    %s;
                    return adjusted;
                }

                int singleStatement(int value) {
                    return (value * 4 + 8) / 2;
                }
            }
            """;

    private static final String DOUBLE_RESULT = "adjusted *= 2";

    private static final String INCREMENT_RESULT = "adjusted++";

    private static final long LARGE_LEADING_STATEMENT_LINE = 3;

    private static final String REPEATED_IN_BLOCK = """
            class Worker {
                void work() {
                    read();
                    write();
                    checkpoint();
                    read();
                    write();
                    checkpoint();
                }
            }
            """;

    private static final String OVERLAPPING_WINDOWS = """
            class Worker {
                void work() {
                    read();
                    read();
                    read();
                    read();
                }
            }
            """;

    private static final String SWITCH_CASE_WINDOWS = """
            class Worker {
                void work(int mode) {
                    switch (mode) {
                        case 0:
                            read();
                            write();
                            checkpoint();
                            break;
                        case 1:
                            read();
                            write();
                            checkpoint();
                            break;
                        default:
                            return;
                    }
                }
            }
            """;

    private static final String SEPARATE_CASE_WINDOWS = """
            class Worker {
                void work(int mode) {
                    switch (mode) {
                        case 0:
                            read();
                        case 1:
                            write();
                        case 2:
                            checkpoint();
                    }
                    switch (mode) {
                        case 3:
                            read();
                        case 4:
                            write();
                        case 5:
                            checkpoint();
                    }
                }
            }
            """;

    private static final String REPEATED_LINKED_WINDOWS = """
            class Worker {
                void first() {
                    read();
                    write();
                    checkpoint();
                }
                void second() {
                    read();
                    write();
                    checkpoint();
                    prepare();
                    run();
                    cleanup();
                }
                void third() {
                    prepare();
                    run();
                    cleanup();
                }
            }
            """;

    private static final long SECOND_CASE_BODY_LINE = 10;

    private static final List<Long> LINKED_REPEAT_LINES = List.of(8L, 16L);

    private static final long SAME_BLOCK_REPEAT_LINE = 6;
    private static final String BINDINGS = """
            class Worker {
                java.time.Instant time;
                Port lookup(Services services) {
                    return services.require(Port.class);
                }
            }
            """;

    private static final String ASSEMBLY = """
            import java.time.Instant;
            class WorkerFactory {
                Instant time;
                Port create(Services services) {
                    return services.require(Port.class);
                }
            }
            """;

    private static final String RETAINED_AND_DEFERRED_LOOKUPS = """
            class WorkerFactory {
                Services services;

                Port retained() {
                    return this.services.require(Port.class);
                }
                Port implicitField() {
                    return services.require(Port.class);
                }
                Supplier<Port> deferred(Services services) {
                    return () -> services.require(Port.class);
                }
                Worker create(Services services) {
                    return new Worker(services.require(Port.class));
                }
            }
            """;

    private static final List<Long> NON_ASSEMBLY_LOOKUP_LINES = List.of(5L, 8L, 11L);

    private static final String WORKER_FACTORY_FILE = "WorkerFactory.java";

    private static final String WORKER_ASSEMBLY_FILE = "WorkerAssembly.java";

    private static final String OTHER_OPERATIONS_FILE = "OtherOperations.java";

    private static final String SERVICES_FILE = "factories/Services.java";

    private static final String OTHER_SERVICES_FILE = "unrelated/Services.java";

    private static final String FACTORY_SERVICE_CONTRACT = """
            package factories;
            public interface Services {
                <T> T require(Class<T> type);
            }
            """;

    private static final String UNRELATED_SERVICE_CONTRACT = """
            package unrelated;
            public interface Services {
                <T> T require(Class<T> type);
            }
            """;

    private static final String WORKER_FACTORY = """
            package factories;
            public interface WorkerFactory {
                Object create(Services services);
                java.util.function.Supplier<Object> deferred(Services services);
            }
            """;

    private static final String WORKER_ASSEMBLY = """
            package factories;
            public abstract class WorkerAssembly implements WorkerFactory {
                protected abstract Object configuration(Services services);
            }
            """;

    private static final String OTHER_OPERATIONS = """
            package unrelated;
            public interface OtherOperations {
                Object create(Services services);
            }
            """;

    private static final String FEATURE_WITH_ASSEMBLY_CONTRACTS = """
            package app;
            import factories.Services;
            import factories.WorkerAssembly;
            import unrelated.OtherOperations;
            final class WorkerFeature extends WorkerAssembly implements OtherOperations {
                Services retained;
                @Override public Object create(Services services) {
                    return services.require(Object.class);
                }
                @Override protected Object configuration(Services services) {
                    return services.require(Object.class);
                }
                @Override public java.util.function.Supplier<Object> deferred(Services services) {
                    return () -> services.require(Object.class);
                }
                @Override public Object create(unrelated.Services services) {
                    return services.require(Object.class);
                }
                Object unrelated(Services services) {
                    return services.require(Object.class);
                }
                Object retained() {
                    return this.retained.require(Object.class);
                }
            }
            """;

    private static final List<Long> INHERITED_NON_ASSEMBLY_LOOKUP_LINES = List.of(14L, 17L, 20L, 23L);

    private static final String INTERNAL_TYPE = "package fixtures; class Worker {}";
    private static final String SAME_NAME_OTHER_PACKAGE = "package unrelated; public class Worker {}";
    private static final String USES_INTERNAL_TYPE = "package fixtures; public class Caller { Worker worker; }";

    private static final int SHORT_BODY_BUDGET = 9;
    private static final int MIN_REPEATED_NODES = 8;

    @TempDir
    Path root;

    @Test
    void distinguishesNestedLongMethodsFromSimpleMethods() throws IOException {
        List<JavaRule> rules = List.of(new DeepNestingRule(1), new LongMethodLogicRule(SHORT_BODY_BUDGET));
        write(WORKER_FILE, STRUCTURE);
        assertEquals(Set.of(DeepNestingRule.RULE_ID, LongMethodLogicRule.RULE_ID), ruleIds(rules));
        write(WORKER_FILE, SIMPLE_STRUCTURE);
        assertEquals(Set.of(), ruleIds(rules));
    }

    @Test
    void countsAlternativeBranchesAtTheSameDepthAndChecksTheirBodies() throws IOException {
        JavaRuleRegistry registry = new JavaRuleRegistry(List.of(new DeepNestingRule(1)));
        JavaProjectAudit audit = new JavaProjectAudit(registry);
        write(WORKER_FILE, ELSE_IF_CHAIN);
        assertEquals(List.of(), audit.audit(this.root).findings());

        write(WORKER_FILE, NESTED_ELSE_IF_BODY);
        assertEquals(NESTED_ELSE_IF_FINDING_LINES, audit.audit(this.root).findings().stream().map(Finding::line).toList());
    }

    @Test
    void detectsRepeatedStatementWindowsEvenWhenTheMethodsReturnDifferentValues() throws IOException {
        List<JavaRule> rules = List.of(new DuplicateLogicWindowRule(MIN_REPEATED_NODES));
        write(WORKER_FILE, BODY_FRAGMENT.formatted(ORIGINAL_WORKER, APPLY_DISCOUNT));
        write(OTHER_WORKER, BODY_FRAGMENT.formatted(SECOND_WORKER, ROUND_RESULT));
        assertEquals(Set.of(DuplicateLogicWindowRule.RULE_ID), ruleIds(rules));
        write(OTHER_WORKER, SIMPLE_STRUCTURE);
        assertEquals(Set.of(), ruleIds(rules));
    }

    @Test
    void detectsRepeatedWindowsStartingWithAStatementThatAlreadyMeetsTheSizeThreshold() throws IOException {
        JavaRuleRegistry registry = new JavaRuleRegistry(List.of(new DuplicateLogicWindowRule(MIN_REPEATED_NODES)));
        JavaProjectAudit audit = new JavaProjectAudit(registry);
        write(WORKER_FILE, LARGE_LEADING_STATEMENT.formatted(ORIGINAL_WORKER, DOUBLE_RESULT));
        write(OTHER_WORKER, LARGE_LEADING_STATEMENT.formatted(SECOND_WORKER, INCREMENT_RESULT));
        assertEquals(List.of(), audit.audit(this.root).findings());

        write(OTHER_WORKER, LARGE_LEADING_STATEMENT.formatted(SECOND_WORKER, DOUBLE_RESULT));
        assertEquals(List.of(LARGE_LEADING_STATEMENT_LINE),
                audit.audit(this.root).findings().stream().map(Finding::line).toList());
    }

    @Test
    void reportsDisjointWindowsInOneBlockButIgnoresOverlappingOccurrences() throws IOException {
        JavaRuleRegistry registry = new JavaRuleRegistry(List.of(new DuplicateLogicWindowRule(MIN_REPEATED_NODES)));
        JavaProjectAudit audit = new JavaProjectAudit(registry);
        write(WORKER_FILE, REPEATED_IN_BLOCK);
        assertEquals(List.of(SAME_BLOCK_REPEAT_LINE), audit.audit(this.root).findings().stream().map(Finding::line).toList());
        write(WORKER_FILE, OVERLAPPING_WINDOWS);
        assertEquals(List.of(), audit.audit(this.root).findings());
    }

    @Test
    void comparesStatementSequencesWithinIndividualSwitchCaseGroups() throws IOException {
        JavaRuleRegistry registry = new JavaRuleRegistry(List.of(new DuplicateLogicWindowRule(MIN_REPEATED_NODES)));
        JavaProjectAudit audit = new JavaProjectAudit(registry);
        write(WORKER_FILE, SWITCH_CASE_WINDOWS);
        assertEquals(List.of(SECOND_CASE_BODY_LINE), audit.audit(this.root).findings().stream().map(Finding::line).toList());
        write(WORKER_FILE, SEPARATE_CASE_WINDOWS);
        assertEquals(List.of(), audit.audit(this.root).findings());
    }

    @Test
    void indexesNewWindowsAfterReportingTheFirstRepeatInAStatementList() throws IOException {
        JavaRuleRegistry registry = new JavaRuleRegistry(List.of(new DuplicateLogicWindowRule(MIN_REPEATED_NODES)));
        JavaProjectAudit audit = new JavaProjectAudit(registry);
        write(WORKER_FILE, REPEATED_LINKED_WINDOWS);
        assertEquals(LINKED_REPEAT_LINES, audit.audit(this.root).findings().stream().map(Finding::line).toList());
    }

    @Test
    void distinguishesLookupInBusinessCodeFromExplicitAssembly() throws IOException {
        List<JavaRule> rules = List.of(new GenericServiceLocatorRule(), new InlineQualifiedTypeRule());
        write(WORKER_FILE, BINDINGS);
        assertEquals(Set.of(GenericServiceLocatorRule.RULE_ID, InlineQualifiedTypeRule.RULE_ID), ruleIds(rules));
        write(WORKER_FILE, ASSEMBLY);
        assertEquals(Set.of(), ruleIds(rules));
    }

    @Test
    void reportsRetainedAndDeferredLookupsInAssemblyTypes() throws IOException {
        List<JavaRule> rules = List.of(new GenericServiceLocatorRule());
        write(WORKER_FILE, RETAINED_AND_DEFERRED_LOOKUPS);
        JavaProjectAudit audit = new JavaProjectAudit(new JavaRuleRegistry(rules));
        List<Long> lines = audit.audit(this.root).findings().stream().map(Finding::line).toList();
        assertEquals(NON_ASSEMBLY_LOOKUP_LINES, lines);
    }

    @Test
    void recognizesOverriddenAssemblyContractsWithoutExemptingOtherLookups() throws IOException {
        write(SERVICES_FILE, FACTORY_SERVICE_CONTRACT);
        write(OTHER_SERVICES_FILE, UNRELATED_SERVICE_CONTRACT);
        write(WORKER_FACTORY_FILE, WORKER_FACTORY);
        write(WORKER_ASSEMBLY_FILE, WORKER_ASSEMBLY);
        write(OTHER_OPERATIONS_FILE, OTHER_OPERATIONS);
        write(WORKER_FILE, FEATURE_WITH_ASSEMBLY_CONTRACTS);

        JavaProjectAudit audit = new JavaProjectAudit(new JavaRuleRegistry(List.of(new GenericServiceLocatorRule())));
        List<Long> lines = audit.audit(this.root).findings().stream().map(Finding::line).toList();
        assertEquals(INHERITED_NON_ASSEMBLY_LOOKUP_LINES, lines);
    }

    @Test
    void usesQualifiedNamesForDuplicateDeclarationsAndFindsUnreferencedInternalTypes() throws IOException {
        List<JavaRule> rules = List.of(new DuplicateTopLevelTypeNameRule(), new UnusedPackagePrivateMainTypeRule());
        write(WORKER_FILE, INTERNAL_TYPE);
        write(OTHER_WORKER, INTERNAL_TYPE);
        assertEquals(Set.of(DuplicateTopLevelTypeNameRule.RULE_ID, UnusedPackagePrivateMainTypeRule.RULE_ID),
                ruleIds(rules));
        write(OTHER_WORKER, SAME_NAME_OTHER_PACKAGE);
        assertEquals(Set.of(UnusedPackagePrivateMainTypeRule.RULE_ID), ruleIds(rules));
        write(OTHER_WORKER, USES_INTERNAL_TYPE);
        assertEquals(Set.of(), ruleIds(rules));
    }

    private Set<String> ruleIds(List<JavaRule> rules) throws IOException {
        return new JavaProjectAudit(new JavaRuleRegistry(rules)).audit(this.root).findings().stream()
            .map(Finding::rule).collect(Collectors.toSet());
    }

    private void write(String file, String source) throws IOException {
        Path target = this.root.resolve(file);
        Files.createDirectories(target.getParent());
        Files.writeString(target, source);
    }

}
