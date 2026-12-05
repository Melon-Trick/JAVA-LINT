/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.rules;

import dev.vriege.javalint.api.Finding.Severity;
import dev.vriege.javalint.api.JavaRule;
import dev.vriege.javalint.api.RuleContext;
import dev.vriege.javalint.api.SourceFile;

public abstract class SourceRule extends JavaRule {

    protected SourceRule(String id, Severity severity) {
        super(id, severity);
    }

    @Override
    public final void evaluate(RuleContext context) {
        for (SourceFile source : context.sources()) {
            evaluate(context, source);
        }
    }

    protected abstract void evaluate(RuleContext context, SourceFile source);

}
