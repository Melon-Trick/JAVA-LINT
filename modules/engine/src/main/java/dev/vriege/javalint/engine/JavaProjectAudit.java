/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.engine;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.util.DocTrees;
import com.sun.source.util.JavacTask;
import com.sun.source.util.Trees;

import dev.vriege.javalint.api.CompiledTypes;
import dev.vriege.javalint.api.Finding;
import dev.vriege.javalint.api.JavaRuleRegistry;
import dev.vriege.javalint.api.RuleContext;
import dev.vriege.javalint.api.SourceFile;
import dev.vriege.javalint.api.TopLevelTypes;
import dev.vriege.javalint.api.TopLevelTypes.Usage;

public final class JavaProjectAudit {

    private static final String JDK_REQUIRED = "Java Lint requires a JDK with the Java compiler.";

    private static final String PARSE_ERROR = "java-parse";

    private static final String OUTSIDE_ROOT = "Source file is outside the project: ";

    private static final String EMPTY_PATH = "";

    static final List<String> JAVAC_OPTIONS = List.of("-proc:none");

    private final JavaRuleRegistry registry;

    public JavaProjectAudit(JavaRuleRegistry registry) {
        this.registry = registry;
    }

    public AuditReport audit(Path project) throws IOException {
        Path root = project.toRealPath();
        JavaSources.Inputs inputs = JavaSources.discover(root);
        return audit(root, inputs.sources(), Optional.empty(), inferredResources(root, inputs.resources()), List.of());
    }

    public AuditReport audit(Path project, List<Path> inputs) throws IOException {
        Path root = project.toRealPath();
        return audit(root, inputs, Optional.empty(), inferredResources(root, JavaSources.discover(root).resources()),
                List.of());
    }

    /**
     * Audits source files with the test roles supplied by the owning build.
     * @param project the common project root
     * @param inputs all Java sources to audit
     * @param testSources sources belonging to test source sets
     * @return the audit report
     * @throws IOException if a source cannot be read or is outside the root
     */
    public AuditReport audit(Path project, List<Path> inputs, Set<Path> testSources) throws IOException {
        Path root = project.toRealPath();
        return audit(root, inputs, Optional.of(testSources),
                inferredResources(root, JavaSources.discover(root).resources()), List.of());
    }

    /** Audits the explicit Java and resource inputs declared by a build. */
    public AuditReport audit(Path project, List<Path> inputs, Set<Path> testSources, RegistrationInputs resources)
            throws IOException {
        return audit(project, inputs, testSources, resources, List.of());
    }

    /** Audits build inputs with the dependencies visible to each source set. */
    public AuditReport audit(Path project, List<Path> inputs, Set<Path> testSources, RegistrationInputs resources,
            List<SourceClassPath> classPaths) throws IOException {
        return audit(project, inputs, testSources, resources, classPaths, Map.of());
    }

    /** Audits build inputs with reusable compiler facts produced for the supplied scopes. */
    public AuditReport audit(Path project, List<Path> inputs, Set<Path> testSources, RegistrationInputs resources,
            List<SourceClassPath> classPaths, Map<SourceClassPath, Path> snapshots) throws IOException {
        return audit(project, inputs, Optional.of(testSources), resources, classPaths, snapshots);
    }

    /** Writes compiler facts for one build-managed group of sources and dependencies. */
    public static void writeSourceFacts(Path project, SourceClassPath scope, Path output) throws IOException {
        Path root = project.toRealPath();
        List<Path> candidates = validateInputs(root, List.copyOf(scope.sources()));
        List<Path> sources = candidates.stream().filter(file -> !JavaSources.isModuleDescriptor(file)).toList();
        JavaCompiler compiler = requireCompiler();
        try (StandardJavaFileManager files = compiler.getStandardFileManager(null, Locale.ROOT, StandardCharsets.UTF_8)) {
            AttributedSourceFacts.compile(root, compiler, files, sources, scope.entries()).write(output);
        }
    }

    private static JavaCompiler requireCompiler() {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            throw new IllegalStateException(JDK_REQUIRED);
        }
        return compiler;
    }

    private static RegistrationInputs inferredResources(Path root, List<Path> resources) {
        Set<Path> tests = resources.stream().filter(path -> TopLevelTypes.isConventionalTestSource(root.relativize(path)))
            .collect(Collectors.toUnmodifiableSet());
        Set<Path> resourceRoots = resources.stream().map(path -> root.resolve(JavaSources.resourceRoot(root.relativize(path))))
            .collect(Collectors.toUnmodifiableSet());
        return new RegistrationInputs(Set.copyOf(resources), tests, resourceRoots);
    }

    private AuditReport audit(Path project, List<Path> inputs, Optional<Set<Path>> testSources,
            RegistrationInputs resources, List<SourceClassPath> classPaths) throws IOException {
        return audit(project, inputs, testSources, resources, classPaths, Map.of());
    }

    private AuditReport audit(Path project, List<Path> inputs, Optional<Set<Path>> testSources,
            RegistrationInputs resources, List<SourceClassPath> classPaths, Map<SourceClassPath, Path> snapshots)
            throws IOException {
        Path root = project.toRealPath();
        if (inputs.isEmpty()) {
            return new AuditReport(0, this.registry.rules().size(), List.of());
        }
        JavaCompiler compiler = requireCompiler();
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        List<Finding> findings = new ArrayList<>();
        List<SourceFile> sources;
        try (StandardJavaFileManager files = compiler.getStandardFileManager(diagnostics, Locale.ROOT,
                StandardCharsets.UTF_8)) {
            sources = parse(root, validateInputs(root, inputs), compiler, diagnostics, files);
            diagnostics.getDiagnostics().stream().filter(entry -> entry.getKind() == Diagnostic.Kind.ERROR)
                .map(entry -> parseFailure(root, entry)).forEach(findings::add);
            TopLevelTypes typeUsage = typeUsage(root, sources, testSources, resources);
            AttributedSourceFacts facts = new AttributedSourceFacts(root, compiler, files, sources, classPaths, snapshots);
            evaluate(root, sources, findings, typeUsage, classPaths, compiler, facts);
        }
        return report(sources.size(), findings);
    }

    private void evaluate(Path root, List<SourceFile> sources, List<Finding> findings, TopLevelTypes typeUsage,
            List<SourceClassPath> classPaths, JavaCompiler compiler, AttributedSourceFacts facts) throws IOException {
        try (StandardJavaFileManager dependencies = compiler.getStandardFileManager(null, Locale.ROOT,
                StandardCharsets.UTF_8)) {
            CompiledTypes compiled = classPaths.isEmpty() ? CompiledTypes.EMPTY
                    : new DependencyClassFiles(dependencies, classPaths);
            this.registry.evaluate(new RuleContext(root, sources, findings::add, typeUsage, compiled, facts, facts));
        }
        catch (UncheckedIOException failure) {
            throw failure.getCause();
        }
    }

    private static TopLevelTypes typeUsage(Path root, List<SourceFile> sources, Optional<Set<Path>> testSources,
            RegistrationInputs resources) throws IOException {
        Predicate<Path> test = testSources.isPresent()
            ? Set.copyOf(validateInputs(root, List.copyOf(testSources.orElseThrow())))::contains
            : path -> TopLevelTypes.isConventionalTestSource(root.relativize(path));
        List<Path> directories = resources.resourceRoots().stream().filter(Files::isDirectory).toList();
        List<Path> resourceRoots = validateInputs(root, directories).stream()
            .sorted(Comparator.comparingInt(Path::getNameCount).reversed()).toList();
        Map<String, Usage> registrations = RuntimeRegistrations.read(validateInputs(root, List.copyOf(resources.resources())),
                Set.copyOf(validateInputs(root, List.copyOf(resources.testResources()))), resourceRoots, resources.launchClasses());
        return new TopLevelTypes(sources, test, registrations);
    }

    private AuditReport report(int sources, List<Finding> findings) {
        findings.sort(Comparator.comparing(Finding::file).thenComparingLong(Finding::line)
            .thenComparingLong(Finding::column).thenComparing(Finding::rule).thenComparing(Finding::message));
        return new AuditReport(sources, this.registry.rules().size(), findings.stream().distinct().toList());
    }

    private static List<Path> validateInputs(Path root, List<Path> inputs) throws IOException {
        List<Path> files = new ArrayList<>(inputs.size());
        for (Path input : inputs) {
            Path file = input.toRealPath();
            if (!file.startsWith(root)) {
                throw new IOException(OUTSIDE_ROOT + file);
            }
            files.add(file);
        }
        return files.stream().distinct().sorted().toList();
    }

    private static List<SourceFile> parse(Path root, List<Path> sources, JavaCompiler compiler,
            DiagnosticCollector<JavaFileObject> diagnostics, StandardJavaFileManager files) throws IOException {
        JavacTask parser = (JavacTask) compiler.getTask(null, files, diagnostics, JAVAC_OPTIONS, null,
                files.getJavaFileObjectsFromPaths(sources));
        Trees trees = Trees.instance(parser);
        DocTrees docs = DocTrees.instance(parser);
        List<SourceFile> result = new ArrayList<>(sources.size());
        for (CompilationUnitTree tree : parser.parse()) {
            Path file = Path.of(tree.getSourceFile().toUri()).toRealPath();
            if (!file.startsWith(root)) {
                throw new IOException(OUTSIDE_ROOT + file);
            }
            result.add(new SourceFile(file, tree, trees.getSourcePositions(), docs));
        }
        return List.copyOf(result);
    }

    private static Finding parseFailure(Path root, Diagnostic<? extends JavaFileObject> error) {
        String file = error.getSource() == null ? EMPTY_PATH
                : root.relativize(Path.of(error.getSource().toUri()).toAbsolutePath().normalize()).toString();
        return new Finding(PARSE_ERROR, Finding.Severity.VIOLATION, file,
                Math.max(1, error.getLineNumber()), Math.max(1, error.getColumnNumber()), error.getMessage(Locale.ROOT));
    }

}
