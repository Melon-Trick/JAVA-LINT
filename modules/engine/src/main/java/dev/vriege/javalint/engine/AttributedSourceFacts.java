/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.engine;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import javax.lang.model.element.VariableElement;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Types;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.StandardLocation;

import com.sun.source.tree.CaseLabelTree;
import com.sun.source.tree.CaseTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ConstantCaseLabelTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.SwitchExpressionTree;
import com.sun.source.tree.SwitchTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.SourcePositions;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.Trees;

import dev.vriege.javalint.api.SourceConstants;
import dev.vriege.javalint.api.SourceFile;
import dev.vriege.javalint.api.SourceSwitches;
import dev.vriege.javalint.rules.ConstantExpression;

/** Retains detached facts from each analyzed source set for the duration of one audit. */
final class AttributedSourceFacts implements SourceSwitches, SourceConstants {

    private final JavaCompiler compiler;
    private final StandardJavaFileManager files;
    private final Set<Path> inputs;
    private final List<SourceClassPath> classPaths;
    private final Map<Site, Integer> counts = new HashMap<>();
    private final Map<Site, Map<Long, ConstantValue>> labels = new HashMap<>();
    private final Map<Field, ConstantValue> values = new HashMap<>();
    private final Map<Path, Integer> scopeCounts = new HashMap<>();
    private final Set<CompilationScope> analyzed = new HashSet<>();
    private List<CompilationScope> scopes;

    AttributedSourceFacts(JavaCompiler compiler, StandardJavaFileManager files, List<SourceFile> inputs,
            List<SourceClassPath> classPaths) {
        this.compiler = compiler;
        this.files = files;
        this.inputs = inputs.stream().filter(source -> source.tree().getModule() == null).map(SourceFile::path)
            .collect(Collectors.toUnmodifiableSet());
        this.classPaths = classPaths;
    }

    @Override
    public Map<Site, Integer> stringCaseCounts(Set<Site> sites) {
        inspectRequested(sites.stream().map(Site::source).collect(Collectors.toSet()));
        Map<Site, Integer> result = new HashMap<>();
        for (Site site : sites) {
            Integer count = this.counts.get(site);
            if (count != null) {
                result.put(site, count);
            }
        }
        return Map.copyOf(result);
    }

    @Override
    public Map<Site, List<String>> stringCaseValues(Set<Site> sites) {
        inspectRequested(sites.stream().map(Site::source).collect(Collectors.toSet()));
        Map<Site, List<String>> result = new HashMap<>();
        for (Site site : sites) {
            int containingScopes = this.scopeCounts.getOrDefault(site.source(), 0);
            List<String> agreed = this.labels.getOrDefault(site, Map.of()).entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(Map.Entry::getValue)
                .filter(value -> value.agreesAcross(containingScopes))
                .map(ConstantValue::text)
                .toList();
            if (!agreed.isEmpty()) {
                result.put(site, agreed);
            }
        }
        return Map.copyOf(result);
    }

    @Override
    public Map<Field, String> stringValues(Set<Field> fields) {
        inspectRequested(fields.stream().map(Field::source).collect(Collectors.toSet()));
        Map<Field, String> result = new HashMap<>();
        for (Field field : fields) {
            ConstantValue constant = this.values.get(field);
            if (constant != null && constant.agreesAcross(this.scopeCounts.getOrDefault(field.source(), 0))) {
                result.put(field, constant.text());
            }
        }
        return Map.copyOf(result);
    }

    private void inspectRequested(Set<Path> requested) {
        if (requested.isEmpty()) {
            return;
        }
        try {
            if (this.scopes == null) {
                this.scopes = compilationScopes();
                for (CompilationScope scope : this.scopes) {
                    for (Path source : scope.sources()) {
                        this.scopeCounts.merge(source, 1, Integer::sum);
                    }
                }
            }
            for (CompilationScope scope : this.scopes) {
                if (!this.analyzed.contains(scope) && scope.sources().stream().anyMatch(requested::contains)) {
                    inspect(scope);
                    this.analyzed.add(scope);
                }
            }
        }
        catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private List<CompilationScope> compilationScopes() throws IOException {
        List<CompilationScope> result = new ArrayList<>();
        Set<Path> remaining = new HashSet<>(this.inputs);
        for (SourceClassPath scope : this.classPaths) {
            List<Path> sources = canonicalSources(scope);
            if (!sources.isEmpty()) {
                remaining.removeAll(sources);
                result.add(new CompilationScope(sources, scope.entries()));
            }
        }
        if (!remaining.isEmpty()) {
            result.add(new CompilationScope(remaining.stream().sorted().toList(), List.of()));
        }
        return result.stream().distinct().toList();
    }

    private List<Path> canonicalSources(SourceClassPath scope) throws IOException {
        List<Path> result = new ArrayList<>();
        for (Path path : scope.sources()) {
            Path file = path.toRealPath();
            if (this.inputs.contains(file)) {
                result.add(file);
            }
        }
        return result.stream().distinct().sorted().toList();
    }

    private void inspect(CompilationScope scope) throws IOException {
        this.files.setLocationFromPaths(StandardLocation.CLASS_PATH,
                scope.entries().stream().filter(Files::exists).toList());
        this.files.setLocationFromPaths(StandardLocation.SOURCE_PATH, List.of());
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        JavacTask task = (JavacTask) this.compiler.getTask(null, this.files, diagnostics,
                JavaProjectAudit.JAVAC_OPTIONS, null, this.files.getJavaFileObjectsFromPaths(scope.sources()));
        Iterable<? extends CompilationUnitTree> units = task.parse();
        task.analyze();
        Map<Path, List<Long>> errors = errorPositions(diagnostics);
        for (CompilationUnitTree unit : units) {
            Path file = Path.of(unit.getSourceFile().toUri());
            new FactScanner(task, file, errors.getOrDefault(file, List.of())).scan(unit, null);
        }
    }

    private static Map<Path, List<Long>> errorPositions(DiagnosticCollector<JavaFileObject> diagnostics) {
        return diagnostics.getDiagnostics().stream()
            .filter(diagnostic -> diagnostic.getKind() == Diagnostic.Kind.ERROR && diagnostic.getSource() != null)
            .collect(Collectors.groupingBy(diagnostic -> Path.of(diagnostic.getSource().toUri()),
                    Collectors.mapping(Diagnostic::getPosition, Collectors.toList())));
    }

    private record CompilationScope(List<Path> sources, List<Path> entries) {
    }

    private record ConstantValue(String text, int observations) {

        ConstantValue merge(ConstantValue other) {
            String agreed = this.text != null && this.text.equals(other.text) ? this.text : null;
            return new ConstantValue(agreed, this.observations + other.observations);
        }

        boolean agreesAcross(int scopes) {
            return this.text != null && this.observations == scopes;
        }

    }

    private final class FactScanner extends TreePathScanner<Void, Void> {

        private final Trees trees;
        private final Types types;
        private final TypeMirror stringType;
        private final Path file;
        private final List<Long> rejected;

        FactScanner(JavacTask task, Path file, List<Long> rejected) {
            this.trees = Trees.instance(task);
            this.types = task.getTypes();
            this.stringType = task.getElements().getTypeElement(String.class.getName()).asType();
            this.file = file;
            this.rejected = rejected;
        }

        @Override
        public Void visitSwitch(SwitchTree node, Void unused) {
            examine(node.getCases());
            return super.visitSwitch(node, unused);
        }

        @Override
        public Void visitSwitchExpression(SwitchExpressionTree node, Void unused) {
            examine(node.getCases());
            return super.visitSwitchExpression(node, unused);
        }

        @Override
        public Void visitVariable(VariableTree node, Void unused) {
            TreePath path = getCurrentPath();
            if (path.getParentPath().getLeaf() instanceof ClassTree && node.getInitializer() != null
                    && this.trees.getElement(path) instanceof VariableElement variable
                    && variable.getConstantValue() instanceof String value && valid(new TreePath(path, node.getInitializer()))) {
                Field field = new Field(this.file, start(path), node.getName().toString());
                AttributedSourceFacts.this.values.merge(field, new ConstantValue(value, 1), ConstantValue::merge);
            }
            return super.visitVariable(node, unused);
        }

        private void examine(List<? extends CaseTree> cases) {
            TreePath path = getCurrentPath();
            Site site = new Site(this.file, start(path));
            Map<Long, ConstantValue> observed = new HashMap<>();
            int count = cases.stream().mapToInt(branch -> observeCases(new TreePath(path, branch), branch, observed))
                .sum();
            AttributedSourceFacts.this.counts.merge(site, count, Math::max);
            if (!observed.isEmpty()) {
                Map<Long, ConstantValue> caseLabels = AttributedSourceFacts.this.labels.computeIfAbsent(site,
                        ignored -> new HashMap<>());
                observed.forEach((offset, value) -> caseLabels.merge(offset, value, ConstantValue::merge));
            }
        }

        private int observeCases(TreePath branchPath, CaseTree branch, Map<Long, ConstantValue> observed) {
            int count = 0;
            for (CaseLabelTree label : branch.getLabels()) {
                if (!(label instanceof ConstantCaseLabelTree constant)) {
                    continue;
                }
                ExpressionTree expression = constant.getConstantExpression();
                TreePath valuePath = new TreePath(new TreePath(branchPath, label), expression);
                if (isString(valuePath)) {
                    count++;
                    if (constantValue(valuePath, expression) instanceof String value) {
                        observed.put(start(valuePath), new ConstantValue(value, 1));
                    }
                }
            }
            return count;
        }

        private Object constantValue(TreePath valuePath, ExpressionTree expression) {
            return ConstantExpression.value(expression, name -> {
                TreePath use = TreePath.getPath(valuePath, name);
                return this.trees.getElement(use) instanceof VariableElement field ? field.getConstantValue() : null;
            });
        }

        private boolean isString(TreePath path) {
            TypeMirror type = this.trees.getTypeMirror(path);
            return type != null && type.getKind() == TypeKind.DECLARED && this.types.isSameType(type, this.stringType)
                    && valid(path);
        }

        private long start(TreePath path) {
            return this.trees.getSourcePositions().getStartPosition(path.getCompilationUnit(), path.getLeaf());
        }

        private boolean valid(TreePath path) {
            CompilationUnitTree unit = path.getCompilationUnit();
            SourcePositions positions = this.trees.getSourcePositions();
            long start = positions.getStartPosition(unit, path.getLeaf());
            long end = positions.getEndPosition(unit, path.getLeaf());
            return this.rejected.stream().noneMatch(offset -> start <= offset && offset < end);
        }

    }

}
