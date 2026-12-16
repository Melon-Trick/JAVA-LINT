/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.api;

import java.nio.file.Path;
import java.util.Objects;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.DocTrees;
import com.sun.source.util.SourcePositions;

public record SourceFile(Path path, CompilationUnitTree tree, SourcePositions positions, DocTrees documentation) {

    private static final String PACKAGE_SEPARATOR = ".";

    private String packageName() {
        Tree namespace = this.tree.getPackageName();
        return (namespace != null) ? namespace.toString() : null;
    }

    public boolean sharesPackage(SourceFile other) {
        return Objects.equals(packageName(), other.packageName());
    }

    public String qualifiedName(String simpleName) {
        String namespace = packageName();
        return (namespace == null) ? simpleName : namespace + PACKAGE_SEPARATOR + simpleName;
    }

    public long line(Tree node) {
        return tree.getLineMap().getLineNumber(start(node));
    }

    public long column(Tree node) {
        return tree.getLineMap().getColumnNumber(start(node));
    }

    public long startPosition(Tree node) {
        return CompilerPositions.start(positions, tree, node);
    }

    private long start(Tree node) {
        return Math.max(0, startPosition(node));
    }

}
