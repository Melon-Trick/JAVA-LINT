/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.rules.style;

import com.sun.source.tree.ImportTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.util.TreeScanner;

import dev.vriege.javalint.api.Finding.Severity;
import dev.vriege.javalint.api.RuleContext;
import dev.vriege.javalint.api.SourceFile;
import dev.vriege.javalint.rules.SourceRule;

public final class InlineQualifiedTypeRule extends SourceRule {

    public static final String RULE_ID = "inline-qualified-type";

    private static final String MESSAGE = "Import the type and use its simple name when there is no name collision.";

    public InlineQualifiedTypeRule() {
        super(RULE_ID, Severity.REVIEW);
    }

    @Override
    protected void evaluate(RuleContext context, SourceFile source) {
        new TreeScanner<Void, Void>() {
            @Override
            public Void visitImport(ImportTree node, Void unused) {
                return null;
            }

            @Override
            public Void visitMemberSelect(MemberSelectTree node, Void unused) {
                String name = node.getIdentifier().toString();
                if (node.getExpression() instanceof MemberSelectTree owner
                        && Character.isUpperCase(name.charAt(0))
                        && owner.toString().codePoints().noneMatch(Character::isUpperCase)) {
                    report(context, source, node, MESSAGE);
                }
                return super.visitMemberSelect(node, unused);
            }
        }.scan(source.tree(), null);
    }

}
