/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.api;

import java.nio.file.Path;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.DocTrees;
import com.sun.source.util.SourcePositions;

public record SourceFile(Path path, CompilationUnitTree tree, SourcePositions positions, DocTrees documentation) {

    public long line(Tree node) {
        return tree.getLineMap().getLineNumber(start(node));
    }

    public long column(Tree node) {
        return tree.getLineMap().getColumnNumber(start(node));
    }

    private long start(Tree node) {
        return Math.max(0, positions.getStartPosition(tree, node));
    }

}
