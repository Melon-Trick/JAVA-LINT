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
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ConstantCaseLabelTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.SwitchExpressionTree;
import com.sun.source.tree.SwitchTree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.SourcePositions;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.Trees;

import dev.vriege.javalint.api.SourceFile;
import dev.vriege.javalint.api.SourceSwitches;

final class AttributedSwitches implements SourceSwitches {

    private final JavaCompiler compiler;
    private final StandardJavaFileManager files;
    private final Set<Path> inputs;
    private final List<SourceClassPath> classPaths;

    AttributedSwitches(JavaCompiler compiler, StandardJavaFileManager files, List<SourceFile> inputs,
            List<SourceClassPath> classPaths) {
        this.compiler = compiler;
        this.files = files;
        this.inputs = inputs.stream().filter(source -> source.tree().getModule() == null).map(SourceFile::path)
            .collect(Collectors.toUnmodifiableSet());
        this.classPaths = classPaths;
    }

    @Override
    public Map<Site, Integer> stringCaseCounts(Set<Site> sites) {
        if (sites.isEmpty()) {
            return Map.of();
        }
        Map<Site, Integer> counts = new HashMap<>();
        Set<Path> requested = sites.stream().map(Site::source).collect(Collectors.toSet());
        Set<Path> remaining = new HashSet<>(this.inputs);
        try {
            for (SourceClassPath scope : this.classPaths) {
                List<Path> sources = canonicalSources(scope);
                remaining.removeAll(sources);
                if (sources.stream().anyMatch(requested::contains)) {
                    inspect(sources, scope.entries(), sites, requested, counts);
                }
            }
            if (remaining.stream().anyMatch(requested::contains)) {
                inspect(remaining.stream().sorted().toList(), List.of(), sites, requested, counts);
            }
        }
        catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
        return Map.copyOf(counts);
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

    private void inspect(List<Path> sources, List<Path> entries, Set<Site> sites, Set<Path> requested,
            Map<Site, Integer> counts) throws IOException {
        this.files.setLocationFromPaths(StandardLocation.CLASS_PATH, entries.stream().filter(Files::exists).toList());
        this.files.setLocationFromPaths(StandardLocation.SOURCE_PATH, List.of());
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        JavacTask task = (JavacTask) this.compiler.getTask(null, this.files, diagnostics,
                JavaProjectAudit.JAVAC_OPTIONS, null, this.files.getJavaFileObjectsFromPaths(sources));
        Iterable<? extends CompilationUnitTree> units = task.parse();
        task.analyze();
        Map<Path, List<Long>> errors = errorPositions(diagnostics);
        for (CompilationUnitTree unit : units) {
            Path file = Path.of(unit.getSourceFile().toUri());
            if (requested.contains(file)) {
                new CaseCounter(task, file, errors.getOrDefault(file, List.of()), sites, counts).scan(unit, null);
            }
        }
    }

    private static Map<Path, List<Long>> errorPositions(DiagnosticCollector<JavaFileObject> diagnostics) {
        return diagnostics.getDiagnostics().stream()
            .filter(diagnostic -> diagnostic.getKind() == Diagnostic.Kind.ERROR && diagnostic.getSource() != null)
            .collect(Collectors.groupingBy(diagnostic -> Path.of(diagnostic.getSource().toUri()),
                    Collectors.mapping(Diagnostic::getPosition, Collectors.toList())));
    }

    private static final class CaseCounter extends TreePathScanner<Void, Void> {

        private final Trees trees;
        private final Types types;
        private final TypeMirror stringType;
        private final Path file;
        private final List<Long> rejected;
        private final Set<Site> sites;
        private final Map<Site, Integer> counts;

        CaseCounter(JavacTask task, Path file, List<Long> rejected, Set<Site> sites, Map<Site, Integer> counts) {
            this.trees = Trees.instance(task);
            this.types = task.getTypes();
            this.stringType = task.getElements().getTypeElement(String.class.getName()).asType();
            this.file = file;
            this.rejected = rejected;
            this.sites = sites;
            this.counts = counts;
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

        private void examine(List<? extends CaseTree> cases) {
            TreePath path = getCurrentPath();
            long start = this.trees.getSourcePositions().getStartPosition(path.getCompilationUnit(), path.getLeaf());
            Site site = new Site(this.file, start);
            if (this.sites.contains(site)) {
                int count = cases.stream().mapToInt(branch -> countCases(new TreePath(path, branch), branch)).sum();
                this.counts.merge(site, count, Math::max);
            }
        }

        private int countCases(TreePath branchPath, CaseTree branch) {
            int count = 0;
            for (CaseLabelTree label : branch.getLabels()) {
                if (label instanceof ConstantCaseLabelTree constant && isString(new TreePath(branchPath, label),
                        constant.getConstantExpression())) {
                    count++;
                }
            }
            return count;
        }

        private boolean isString(TreePath label, ExpressionTree expression) {
            TypeMirror type = this.trees.getTypeMirror(new TreePath(label, expression));
            if (type == null || type.getKind() != TypeKind.DECLARED || !this.types.isSameType(type, this.stringType)) {
                return false;
            }
            CompilationUnitTree unit = label.getCompilationUnit();
            SourcePositions positions = this.trees.getSourcePositions();
            long start = positions.getStartPosition(unit, expression);
            long end = positions.getEndPosition(unit, expression);
            return this.rejected.stream().noneMatch(offset -> start <= offset && offset < end);
        }

    }

}
