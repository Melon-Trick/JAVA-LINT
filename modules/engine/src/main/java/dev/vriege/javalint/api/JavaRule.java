/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.api;

import java.util.Objects;

import com.sun.source.tree.Tree;

public abstract class JavaRule {

    private final String id;

    private final Finding.Severity severity;

    protected JavaRule(String id, Finding.Severity severity) {
        this.id = Objects.requireNonNull(id);
        this.severity = Objects.requireNonNull(severity);
    }

    public final String id() {
        return this.id;
    }

    public abstract void evaluate(RuleContext context);

    protected final void report(RuleContext context, SourceFile source, Tree node, String message) {
        context.report(this.id, this.severity, source, node, message);
    }

}
