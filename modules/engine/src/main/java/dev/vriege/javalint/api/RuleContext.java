/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.api;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

import com.sun.source.tree.Tree;

public record RuleContext(Path root, List<SourceFile> sources, Consumer<Finding> findings, TopLevelTypes typeUsage) {

    public void report(String id, Finding.Severity severity, SourceFile source, Tree node, String message) {
        findings.accept(new Finding(id, severity, root.relativize(source.path()).toString(),
                source.line(node), source.column(node), message));
    }

}
