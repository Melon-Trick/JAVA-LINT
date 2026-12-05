/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.api;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import javax.lang.model.element.Modifier;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.ImportTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreeScanner;

public final class TopLevelTypes {

    private static final String TEST_PREFIX = "test";

    private static final String TEST_SUFFIX = "Test";

    private static final String SOURCE_ROOT = "src";

    private final List<Declaration> declarations = new ArrayList<>();

    private final Map<String, Usage> references = new HashMap<>();

    public TopLevelTypes(Path root, List<SourceFile> sources) {
        this(sources, source -> isTest(root.relativize(source)));
    }

    public TopLevelTypes(List<SourceFile> sources, Predicate<Path> testSource) {
        for (SourceFile source : sources) {
            index(source, testSource.test(source.path()));
        }
    }

    public List<Declaration> declarations() {
        return List.copyOf(this.declarations);
    }

    public Usage references(Declaration declaration) {
        return this.references.getOrDefault(declaration.node().getSimpleName().toString(), Usage.NONE);
    }

    private void index(SourceFile source, boolean test) {
        for (Tree tree : source.tree().getTypeDecls()) {
            if (tree instanceof ClassTree type) {
                this.declarations.add(new Declaration(source, type, test));
                String self = type.getSimpleName().toString();
                new TreeScanner<Void, Void>() {
                    @Override
                    public Void visitImport(ImportTree node, Void unused) {
                        return null;
                    }

                    @Override
                    public Void visitIdentifier(IdentifierTree node, Void unused) {
                        reference(node.getName().toString(), self, test);
                        return super.visitIdentifier(node, unused);
                    }

                    @Override
                    public Void visitMemberSelect(MemberSelectTree node, Void unused) {
                        reference(node.getIdentifier().toString(), self, test);
                        return super.visitMemberSelect(node, unused);
                    }
                }.scan(type, null);
            }
        }
    }

    private void reference(String name, String self, boolean test) {
        if (!self.equals(name) && !name.isEmpty() && Character.isUpperCase(name.codePointAt(0))) {
            Usage use = test ? Usage.TEST_ONLY : Usage.PRODUCTION;
            this.references.merge(name, use, Usage::strongest);
        }
    }

    private static boolean isTest(Path source) {
        for (int index = 0; index + 1 < source.getNameCount(); index++) {
            if (source.getName(index).toString().equals(SOURCE_ROOT)) {
                String name = source.getName(index + 1).toString();
                return name.equals(TEST_PREFIX) || name.endsWith(TEST_SUFFIX) || name.startsWith(TEST_PREFIX)
                        && Character.isUpperCase(name.codePointAt(TEST_PREFIX.length()));
            }
        }
        return false;
    }

    public record Declaration(SourceFile source, ClassTree node, boolean test) {

        private static final Set<Modifier> PUBLIC_API = Set.of(Modifier.PUBLIC, Modifier.PROTECTED);

        public boolean packagePrivate() {
            return this.node.getModifiers().getFlags().stream().noneMatch(PUBLIC_API::contains);
        }

    }

    public enum Usage {
        NONE, TEST_ONLY, PRODUCTION;

        private static Usage strongest(Usage first, Usage second) {
            return first.compareTo(second) >= 0 ? first : second;
        }

    }

}
